package com.uagrm.colabmodel.interop;

import com.uagrm.colabmodel.modelcore.mapping.InferenciaDeAtributos;
import com.uagrm.colabmodel.modelcore.metamodel.RelationKind;

import java.util.List;
import java.util.UUID;

/**
 * Lo leido, ya cruzado con el diagrama y listo para que el usuario lo REVISE.
 *
 * No escribe nada. El cliente la muestra, el usuario la corrige, y recien
 * entonces se convierte en comandos y entra como un BATCH por el bus.
 *
 * @param formato     el lector que la produjo ("JSON", "XMI", "SQL")
 * @param fuente      el nombre del archivo
 * @param advertencias lo que el lector no pudo leer o tuvo que asumir (Regla 10)
 */
public record PropuestaDeImportacion(String formato, String fuente, List<ClasePropuesta> clases,
                                     List<RelacionPropuesta> relaciones, List<String> advertencias) {

    /**
     * @param clave       la del archivo: las relaciones la usan para referirse a esta clase
     * @param id          UUID reservado para crearla. Los ids los asigna el cliente
     *                    (ADR-007), asi que proponerlo de antemano no rompe nada
     * @param idExistente no nulo si el diagrama ya tiene una clase con ese nombre
     * @param posicion    donde estaba en el diagrama del archivo, o null si no vino dibujada
     */
    public record ClasePropuesta(String clave, UUID id, String nombre, String estereotipo, boolean abstracta,
                                 UUID idExistente, List<AtributoPropuesto> atributos,
                                 List<MetodoPropuesto> metodos, ModeloLeido.Posicion posicion, String idExterno) {
        public ClasePropuesta(String clave, UUID id, String nombre, String estereotipo, boolean abstracta,
                              UUID idExistente, List<AtributoPropuesto> atributos,
                              List<MetodoPropuesto> metodos, ModeloLeido.Posicion posicion) {
            this(clave, id, nombre, estereotipo, abstracta, idExistente, atributos, metodos, posicion, null);
        }
    }

    /**
     * @param tipoLeido  como venia en el archivo, para mostrarlo al lado del sugerido
     * @param tipo       el que se va a usar si el usuario no lo cambia
     * @param yaExiste   la clase existente ya tiene un atributo con ese nombre
     * @param sugerencia rol, confianza y motivo (InferenciaDeAtributos)
     * @param visibilidad     la del archivo, o null (se crea con la de siempre)
     * @param valorPorDefecto el del archivo, o null
     */
    public record AtributoPropuesto(String nombre, String tipoLeido, String tipo, boolean pk, boolean requerido,
                                    boolean unico, boolean multivaluado, boolean derivado, boolean claveParcial,
                                    boolean yaExiste, InferenciaDeAtributos.Sugerencia sugerencia,
                                    String visibilidad, String valorPorDefecto, boolean esEstatico,
                                    boolean soloLectura, String idExterno) {
        /** Sin identificador externo (rebanada f: null). */
        public AtributoPropuesto(String nombre, String tipoLeido, String tipo, boolean pk, boolean requerido,
                                 boolean unico, boolean multivaluado, boolean derivado, boolean claveParcial,
                                 boolean yaExiste, InferenciaDeAtributos.Sugerencia sugerencia,
                                 String visibilidad, String valorPorDefecto, boolean esEstatico,
                                 boolean soloLectura) {
            this(nombre, tipoLeido, tipo, pk, requerido, unico, multivaluado, derivado, claveParcial, yaExiste,
                    sugerencia, visibilidad, valorPorDefecto, esEstatico, soloLectura, null);
        }

        /** Con visibilidad y valor por defecto, sin isStatic ni isReadOnly (rebanada c: false). */
        public AtributoPropuesto(String nombre, String tipoLeido, String tipo, boolean pk, boolean requerido,
                                 boolean unico, boolean multivaluado, boolean derivado, boolean claveParcial,
                                 boolean yaExiste, InferenciaDeAtributos.Sugerencia sugerencia,
                                 String visibilidad, String valorPorDefecto) {
            this(nombre, tipoLeido, tipo, pk, requerido, unico, multivaluado, derivado, claveParcial, yaExiste,
                    sugerencia, visibilidad, valorPorDefecto, false, false);
        }

        /** Sin visibilidad ni valor por defecto: la IA y los formatos que no los traen. */
        public AtributoPropuesto(String nombre, String tipoLeido, String tipo, boolean pk, boolean requerido,
                                 boolean unico, boolean multivaluado, boolean derivado, boolean claveParcial,
                                 boolean yaExiste, InferenciaDeAtributos.Sugerencia sugerencia) {
            this(nombre, tipoLeido, tipo, pk, requerido, unico, multivaluado, derivado, claveParcial, yaExiste,
                    sugerencia, null, null, false, false);
        }
    }

    /**
     * Un metodo del archivo, listo para su tilde en la revision (REGLA 6).
     *
     * @param yaExiste la clase existente ya tiene un metodo con ese nombre
     */
    public record MetodoPropuesto(String nombre, String tipoRetorno, List<ModeloLeido.ParametroLeido> parametros,
                                  boolean yaExiste, String visibilidad, boolean esEstatico, boolean esAbstracto,
                                  String idExterno) {
        public MetodoPropuesto(String nombre, String tipoRetorno, List<ModeloLeido.ParametroLeido> parametros,
                               boolean yaExiste, String visibilidad, boolean esEstatico, boolean esAbstracto) {
            this(nombre, tipoRetorno, parametros, yaExiste, visibilidad, esEstatico, esAbstracto, null);
        }

        public MetodoPropuesto(String nombre, String tipoRetorno, List<ModeloLeido.ParametroLeido> parametros,
                               boolean yaExiste) {
            this(nombre, tipoRetorno, parametros, yaExiste, null, false, false);
        }
    }

    public record RelacionPropuesta(String claveOrigen, String claveDestino, RelationKind tipo, String nombre,
                                    String multiplicidadOrigen, String multiplicidadDestino,
                                    String rolOrigen, String rolDestino, boolean identificadora,
                                    Boolean navegableOrigen, Boolean navegableDestino, String idExterno) {
        public RelacionPropuesta(String claveOrigen, String claveDestino, RelationKind tipo, String nombre,
                                 String multiplicidadOrigen, String multiplicidadDestino,
                                 String rolOrigen, String rolDestino, boolean identificadora) {
            this(claveOrigen, claveDestino, tipo, nombre, multiplicidadOrigen, multiplicidadDestino,
                    rolOrigen, rolDestino, identificadora, null, null, null);
        }
    }
}
