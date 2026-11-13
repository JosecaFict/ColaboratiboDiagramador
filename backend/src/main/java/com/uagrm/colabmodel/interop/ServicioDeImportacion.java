package com.uagrm.colabmodel.interop;

import com.uagrm.colabmodel.modelcore.mapping.InferenciaDeAtributos;
import com.uagrm.colabmodel.modelcore.metamodel.UmlAttribute;
import com.uagrm.colabmodel.modelcore.metamodel.UmlAttributeRepository;
import com.uagrm.colabmodel.modelcore.metamodel.UmlClass;
import com.uagrm.colabmodel.modelcore.metamodel.UmlClassRepository;
import com.uagrm.colabmodel.modelcore.metamodel.UmlMethod;
import com.uagrm.colabmodel.modelcore.metamodel.UmlMethodRepository;
import com.uagrm.colabmodel.modelcore.metamodel.UmlRelationship;
import com.uagrm.colabmodel.modelcore.metamodel.UmlRelationshipRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.*;
import java.util.stream.Collectors;

/**
 * Convierte un archivo en una propuesta revisable.
 *
 * Tres pasos, siempre los mismos sin importar el formato:
 *   1. el lector que corresponda lo lee (ModeloLeido);
 *   2. se cruza con el diagrama: que clases ya existen, que atributos ya estan;
 *   3. cada atributo recibe su sugerencia de tipo y rol.
 *
 * Lectura pura: la escritura llega despues, como BATCH, si el usuario confirma.
 */
@Service
public class ServicioDeImportacion {

    private final List<LectorDeModelo> lectores;
    private final UmlClassRepository classes;
    private final UmlAttributeRepository attributes;
    private final UmlMethodRepository methods;
    /** Null en las pruebas que no miran las relaciones existentes: entonces no se filtra ninguna. */
    private final UmlRelationshipRepository relationships;

    @Autowired
    public ServicioDeImportacion(List<LectorDeModelo> lectores, UmlClassRepository classes,
                                 UmlAttributeRepository attributes, UmlMethodRepository methods,
                                 UmlRelationshipRepository relationships) {
        this.lectores = lectores;
        this.classes = classes;
        this.attributes = attributes;
        this.methods = methods;
        this.relationships = relationships;
    }

    public ServicioDeImportacion(List<LectorDeModelo> lectores, UmlClassRepository classes,
                                 UmlAttributeRepository attributes, UmlMethodRepository methods) {
        this(lectores, classes, attributes, methods, null);
    }

    /** Los formatos que se pueden importar hoy, para decirlo cuando llega otro. */
    public List<String> formatosSoportados() {
        return lectores.stream().map(LectorDeModelo::formato).toList();
    }

    @Transactional(readOnly = true)
    public PropuestaDeImportacion proponer(UUID diagramId, String nombreArchivo, byte[] contenido) {
        LectorDeModelo lector = lectores.stream().filter(l -> l.acepta(nombreArchivo, contenido)).findFirst()
                .orElseThrow(() -> new FormatoNoSoportadoException("No se puede importar \"" + nombreArchivo
                        + "\". Formatos soportados hoy: " + String.join(", ", formatosSoportados())));
        ModeloLeido leido = lector.leer(contenido);
        return cruzarConElDiagrama(diagramId, nombreArchivo, leido);
    }

    private static final com.fasterxml.jackson.databind.ObjectMapper JSON = new com.fasterxml.jackson.databind.ObjectMapper();

    /**
     * Un metodo "ya existe" si coincide la FIRMA (nombre + tipos de los
     * parametros), como en CommandApplier: pagar(String) no es el pagar(int)
     * que ya estaba, es una sobrecarga y tiene que poder entrar (T-05).
     */
    static String firma(UmlMethod m) {
        List<String> tipos = new ArrayList<>();
        try {
            for (var p : JSON.readTree(m.getParams() == null ? "[]" : m.getParams())) {
                tipos.add(p.path("type").asText("string"));
            }
        } catch (com.fasterxml.jackson.core.JsonProcessingException e) {
            // Una fila corrupta cuenta como sin parametros, igual que en CommandApplier.
        }
        return firma(m.getName(), tipos);
    }

    static String firma(ModeloLeido.MetodoLeido m) {
        return firma(m.nombre(), m.parametros().stream().map(ModeloLeido.ParametroLeido::tipo).toList());
    }

    private static String firma(String nombre, List<String> tipos) {
        return nombre.toLowerCase(Locale.ROOT) + "(" + tipos.stream()
                .map(t -> t == null ? "string" : t.toLowerCase(Locale.ROOT)).collect(Collectors.joining(", ")) + ")";
    }

    PropuestaDeImportacion cruzarConElDiagrama(UUID diagramId, String fuente, ModeloLeido leido) {
        List<UmlClass> existentes = classes.findByDiagramIdAndDeletedAtIsNullOrderByNameAsc(diagramId);
        Map<String, UmlClass> existentePorNombre = existentes.stream()
                .collect(Collectors.toMap(c -> c.getName().toLowerCase(Locale.ROOT), c -> c, (a, b) -> a));
        Map<UUID, Set<String>> atributosExistentes = new HashMap<>();
        Map<UUID, Set<String>> metodosExistentes = new HashMap<>();
        if (!existentes.isEmpty()) {
            List<UUID> ids = existentes.stream().map(UmlClass::getId).toList();
            for (UmlAttribute a : attributes.findByClassIdInOrderByOrdinalAsc(ids)) {
                atributosExistentes.computeIfAbsent(a.getClassId(), k -> new HashSet<>())
                        .add(a.getName().toLowerCase(Locale.ROOT));
            }
            for (UmlMethod m : methods.findByClassIdInOrderByOrdinalAsc(ids)) {
                metodosExistentes.computeIfAbsent(m.getClassId(), k -> new HashSet<>()).add(firma(m));
            }
        }

        // Para sugerir, las clases que "existen" son las del diagrama MAS las
        // del archivo: idProveedor es una FK si Proveedor viene en el mismo modelo.
        Map<String, UmlClass> figuraDe = new LinkedHashMap<>();
        List<UmlClass> universo = new ArrayList<>(existentes);
        for (ModeloLeido.ClaseLeida c : leido.clases()) {
            UmlClass yaEsta = existentePorNombre.get(c.nombre().toLowerCase(Locale.ROOT));
            if (yaEsta != null) {
                figuraDe.put(c.clave(), yaEsta);
                continue;
            }
            UmlClass figura = new UmlClass();
            figura.setId(UUID.randomUUID());
            figura.setDiagramId(diagramId);
            figura.setName(c.nombre());
            figura.setStereotype(c.estereotipo());
            figuraDe.put(c.clave(), figura);
            universo.add(figura);
        }

        List<String> advertencias = new ArrayList<>(leido.advertencias());
        List<PropuestaDeImportacion.ClasePropuesta> clases = new ArrayList<>();
        for (ModeloLeido.ClaseLeida c : leido.clases()) {
            UmlClass figura = figuraDe.get(c.clave());
            boolean existe = existentePorNombre.containsKey(c.nombre().toLowerCase(Locale.ROOT));
            Set<String> yaTiene = existe ? atributosExistentes.getOrDefault(figura.getId(), Set.of()) : Set.of();
            Set<String> yaTieneMetodo = existe ? metodosExistentes.getOrDefault(figura.getId(), Set.of()) : Set.of();

            List<PropuestaDeImportacion.AtributoPropuesto> atributos = new ArrayList<>();
            for (ModeloLeido.AtributoLeido a : c.atributos()) {
                InferenciaDeAtributos.Sugerencia s = InferenciaDeAtributos.sugerir(a.nombre(), a.tipoLeido(),
                        figura, universo);
                // La PK sale del archivo; que parezca clave natural es una sugerencia
                // que el usuario ve y decide, no algo que se marque solo.
                atributos.add(new PropuestaDeImportacion.AtributoPropuesto(a.nombre(), a.tipoLeido(), s.dataType(),
                        a.pk(), a.requerido(), a.unico(), a.multivaluado(), a.derivado(), a.claveParcial(),
                        yaTiene.contains(a.nombre().toLowerCase(Locale.ROOT)), s, a.visibilidad(),
                        a.valorPorDefecto(), a.esEstatico(), a.soloLectura(), a.idExterno()));
            }
            List<PropuestaDeImportacion.MetodoPropuesto> metodosPropuestos = new ArrayList<>();
            for (ModeloLeido.MetodoLeido m : c.metodos()) {
                metodosPropuestos.add(new PropuestaDeImportacion.MetodoPropuesto(m.nombre(), m.tipoRetorno(),
                        m.parametros(), yaTieneMetodo.contains(firma(m)), m.visibilidad(), m.esEstatico(),
                        m.esAbstracto(), m.idExterno()));
            }
            clases.add(new PropuestaDeImportacion.ClasePropuesta(c.clave(), figura.getId(), c.nombre(),
                    c.estereotipo(), c.abstracta(), existe ? figura.getId() : null, List.copyOf(atributos),
                    List.copyOf(metodosPropuestos), leido.posiciones().get(c.clave()), c.idExterno()));
        }

        long repetidas = clases.stream().filter(c -> c.idExistente() != null).count();
        if (repetidas > 0) {
            advertencias.add(repetidas + (repetidas == 1 ? " clase ya existe" : " clases ya existen")
                    + " en el diagrama: no se crean de nuevo, se les agregan los atributos que les falten.");
        }

        // Reimportar el mismo archivo no duplica relaciones: una que ya existe entre las mismas clases (ya
        // existentes), con el mismo tipo y el mismo nombre, no entra en la propuesta.
        Set<String> relacionesExistentes = new HashSet<>();
        if (relationships != null && !existentes.isEmpty()) {
            for (UmlRelationship r : relationships.findByDiagramIdAndDeletedAtIsNull(diagramId)) {
                relacionesExistentes.add(huellaDeRelacion(r.getSourceClassId(), r.getTargetClassId(), r.getKind(),
                        r.getName(), r.getSourceRole(), r.getTargetRole()));
            }
        }
        Map<String, UUID> idExistentePorClave = new HashMap<>();
        for (PropuestaDeImportacion.ClasePropuesta c : clases) {
            if (c.idExistente() != null) idExistentePorClave.put(c.clave(), c.idExistente());
        }
        long yaExisten = 0;
        List<PropuestaDeImportacion.RelacionPropuesta> relaciones = new ArrayList<>();
        for (ModeloLeido.RelacionLeida r : leido.relaciones()) {
            UUID origen = idExistentePorClave.get(r.claveOrigen());
            UUID destino = idExistentePorClave.get(r.claveDestino());
            if (origen != null && destino != null
                    && relacionesExistentes.contains(huellaDeRelacion(origen, destino, r.tipo(), r.nombre(),
                            r.rolOrigen(), r.rolDestino()))) {
                yaExisten++;
                continue;
            }
            relaciones.add(new PropuestaDeImportacion.RelacionPropuesta(r.claveOrigen(), r.claveDestino(), r.tipo(),
                    r.nombre(), r.multiplicidadOrigen(), r.multiplicidadDestino(), r.rolOrigen(), r.rolDestino(),
                    r.identificadora(), r.navegableOrigen(), r.navegableDestino(), r.idExterno()));
        }
        if (yaExisten > 0) {
            advertencias.add(yaExisten + (yaExisten == 1 ? " relacion ya existe" : " relaciones ya existen")
                    + " en el diagrama, no se crean de nuevo.");
        }

        return new PropuestaDeImportacion(leido.formato(), fuente, List.copyOf(clases), relaciones,
                List.copyOf(advertencias));
    }

    /** Clases, tipo, nombre y roles de cada extremo (R1: dos asociaciones que solo difieren en el rol son distintas). */
    private static String huellaDeRelacion(UUID origen, UUID destino, Object tipo, String nombre,
                                           String rolOrigen, String rolDestino) {
        return origen + ">" + destino + ":" + tipo + ":" + normal(nombre) + ":" + normal(rolOrigen) + ":"
                + normal(rolDestino);
    }

    private static String normal(String texto) {
        return texto == null ? "" : texto.trim().toLowerCase(Locale.ROOT);
    }
}
