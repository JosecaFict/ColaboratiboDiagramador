package com.uagrm.colabmodel.versiones;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.JsonNodeFactory;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.uagrm.colabmodel.modelcore.metamodel.ErKind;
import com.uagrm.colabmodel.modelcore.metamodel.InheritanceStrategy;
import com.uagrm.colabmodel.modelcore.metamodel.NotationView;
import com.uagrm.colabmodel.modelcore.metamodel.RelationKind;
import com.uagrm.colabmodel.modelcore.metamodel.Visibility;
import com.uagrm.colabmodel.project.DiagramSnapshot;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Contrato v1, rebanadas (d), (e) y (f), en versiones: direction de los parametros, navegabilidad de la relacion
 * e identificador externo. Una version guardada ANTES de V15 no trae ninguno de los tres y no debe dar una
 * diferencia falsa contra el modelo vivo (direction ausente = in; navegabilidad y externalId ausentes = null).
 * Que el plan se aplique por el bus contra la base real lo prueba VersionesTest (necesita PostgreSQL).
 */
class DireccionNavegabilidadEIdExternoEnVersionesTest {

    private static final JsonNodeFactory JSON = JsonNodeFactory.instance;

    private final UUID diagrama = UUID.randomUUID();
    private final UUID libro = UUID.randomUUID();
    private final UUID autor = UUID.randomUUID();
    private final UUID buscar = UUID.randomUUID();
    private final UUID escribe = UUID.randomUUID();

    /**
     * Una foto como la guarda un commit. `direccion` null = el parametro no trae la clave (foto anterior a V15).
     * `nav` null = la relacion no trae navegabilidad; `externo` null = sin identificador externo.
     */
    private ObjectNode foto(String direccion, Boolean nav, String externo, boolean conRelacion) {
        ObjectNode raiz = JSON.objectNode();
        raiz.put("id", diagrama.toString());
        ArrayNode clases = raiz.putArray("classes");
        ObjectNode c = clases.addObject();
        c.put("id", libro.toString()).put("name", "Libro").put("isAbstract", false).put("weak", false)
                .put("erKind", "STRONG").put("inheritanceStrategy", "JOINED");
        if (externo != null) c.put("externalId", externo);
        c.putArray("attributes");
        ArrayNode metodos = c.putArray("methods");
        ObjectNode m = metodos.addObject();
        m.put("id", buscar.toString()).put("classId", libro.toString()).put("name", "buscar")
                .put("returnType", "void").put("visibility", "PUBLIC").put("ordinal", 0);
        ObjectNode p = m.putArray("params").addObject();
        p.put("name", "isbn").put("type", "string");
        if (direccion != null) p.put("direction", direccion);
        ObjectNode a = clases.addObject();
        a.put("id", autor.toString()).put("name", "Autor").put("isAbstract", false).put("weak", false)
                .put("erKind", "STRONG").put("inheritanceStrategy", "JOINED");
        a.putArray("attributes");
        a.putArray("methods");
        ArrayNode rels = raiz.putArray("relationships");
        if (conRelacion) {
            ObjectNode r = rels.addObject();
            r.put("id", escribe.toString()).put("sourceClassId", autor.toString())
                    .put("targetClassId", libro.toString()).put("kind", "ASSOCIATION").put("degree", 2);
            if (nav != null) r.put("targetNavigable", nav);
            if (externo != null) r.put("externalId", externo);
        }
        raiz.putArray("layout");
        raiz.putArray("decisions");
        return raiz;
    }

    private Foto leer(String direccion, Boolean nav, String externo) {
        return Foto.leer(foto(direccion, nav, externo, true));
    }

    private Foto vivo(String direccion, Boolean nav, String externo) {
        var metodo = new DiagramSnapshot.Metodo(buscar, libro, "buscar", "void",
                List.of(new DiagramSnapshot.Parametro("isbn", "string", direccion)), Visibility.PUBLIC, 0, false,
                false, null);
        var clase = new DiagramSnapshot.Clase(libro, diagrama, "Libro", null, false, false, ErKind.STRONG,
                InheritanceStrategy.JOINED, List.of(), List.of(metodo), externo);
        var otra = new DiagramSnapshot.Clase(autor, diagrama, "Autor", null, false, false, ErKind.STRONG,
                InheritanceStrategy.JOINED, List.of(), List.of(), null);
        var relacion = new DiagramSnapshot.Relacion(escribe, diagrama, autor, libro, RelationKind.ASSOCIATION, null,
                null, null, null, null, false, null, null, 2, null, nav, externo);
        return Foto.de(new DiagramSnapshot(diagrama, "D", 1, NotationView.CLASS, List.of(clase, otra),
                List.of(relacion), List.of()), List.of());
    }

    @Test
    void una_version_anterior_a_V15_no_da_diferencias_falsas_contra_el_modelo_vivo() {
        Foto vieja = leer(null, null, null);

        assertThat(vieja.metodos.get(buscar).campo("params").get(0).path("direction").asText()).isEqualTo("in");
        assertThat(vieja.relaciones.get(escribe).campo("targetNavigable").isNull()).isTrue();
        assertThat(vieja.clases.get(libro).campo("externalId").isNull()).isTrue();
        assertThat(Diferencias.vacio(Diferencias.entre(vieja, vivo("in", null, null)))).isTrue();
        assertThat(PlanDeCambios.de(vivo("in", null, null), vieja)).isEmpty();
    }

    @Test
    void los_tres_campos_sobreviven_a_guardar_y_releer() {
        Foto nueva = leer("inout", true, "EAID_7");
        Foto releida = Foto.leer(nueva.aJson());

        assertThat(releida.metodos.get(buscar).campo("params").get(0).path("direction").asText()).isEqualTo("inout");
        assertThat(releida.relaciones.get(escribe).campo("targetNavigable").asBoolean()).isTrue();
        assertThat(releida.clases.get(libro).campo("externalId").asText()).isEqualTo("EAID_7");
        assertThat(Diferencias.vacio(Diferencias.entre(nueva, releida))).isTrue();
    }

    @Test
    void cambiar_la_direccion_aparece_como_cambio_de_params() {
        ObjectNode d = Diferencias.entre(leer("in", null, null), leer("out", null, null));

        assertThat(d.at("/metodos/modificadas/0/cambios/0/campo").asText()).isEqualTo("params");
    }

    @Test
    void restaurar_otra_direccion_quita_y_vuelve_a_agregar_el_metodo_con_la_direccion() {
        List<ObjectNode> plan = PlanDeCambios.de(leer("in", null, null), leer("out", null, null));

        assertThat(plan).extracting(c -> c.path("type").asText()).containsExactly("REMOVE_METHOD", "ADD_METHOD");
        JsonNode agregado = plan.get(1).path("payload");
        assertThat(agregado.path("params").get(0).path("direction").asText()).isEqualTo("out");
    }

    @Test
    void restaurar_otra_navegabilidad_actualiza_la_relacion_sin_tocar_el_identificador_externo() {
        List<ObjectNode> plan = PlanDeCambios.de(leer("in", null, "EAID_7"), leer("in", false, "EAID_8"));

        List<ObjectNode> deRelacion = plan.stream().filter(c -> c.path("type").asText().endsWith("RELATION")).toList();
        assertThat(deRelacion).hasSize(1);
        JsonNode p = deRelacion.get(0).path("payload");
        assertThat(deRelacion.get(0).path("type").asText()).isEqualTo("UPDATE_RELATION");
        assertThat(p.path("targetNavigable").asBoolean(true)).isFalse();
        assertThat(p.has("externalId")).isFalse();
    }

    @Test
    void volver_a_sin_especificar_manda_null_explicito() {
        List<ObjectNode> plan = PlanDeCambios.de(leer("in", true, null), leer("in", null, null));

        JsonNode p = plan.stream().filter(c -> c.path("type").asText().equals("UPDATE_RELATION"))
                .findFirst().orElseThrow().path("payload");
        assertThat(p.has("targetNavigable")).isTrue();
        assertThat(p.get("targetNavigable").isNull()).isTrue();
    }

    @Test
    void recrear_en_la_restauracion_lleva_navegabilidad_e_identificador_externo() {
        Foto sinRelacion = Foto.leer(foto("in", null, null, false));

        List<ObjectNode> plan = PlanDeCambios.de(sinRelacion, leer("in", true, "EAID_5"));

        ObjectNode crear = plan.stream().filter(c -> c.path("type").asText().equals("CREATE_RELATION"))
                .findFirst().orElseThrow();
        assertThat(crear.path("payload").path("targetNavigable").asBoolean()).isTrue();
        assertThat(crear.path("payload").path("externalId").asText()).isEqualTo("EAID_5");
    }

    @Test
    void recrear_la_clase_por_cambio_de_estereotipo_conserva_su_identificador_externo() {
        ObjectNode viva = foto("in", null, "EAID_6", true);
        ObjectNode deseada = foto("in", null, "EAID_6", true);
        ((ObjectNode) deseada.path("classes").get(0)).put("stereotype", "interface");

        List<ObjectNode> plan = PlanDeCambios.de(Foto.leer(viva), Foto.leer(deseada));

        ObjectNode crear = plan.stream().filter(c -> c.path("type").asText().equals("CREATE_CLASS")).findFirst()
                .orElseThrow();
        assertThat(crear.path("payload").path("externalId").asText()).isEqualTo("EAID_6");
    }
}
