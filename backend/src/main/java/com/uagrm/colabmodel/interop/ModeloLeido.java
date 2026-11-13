package com.uagrm.colabmodel.interop;

import com.uagrm.colabmodel.modelcore.metamodel.RelationKind;

import java.util.List;
import java.util.Map;

/**
 * Lo que un lector sacó de un archivo, TAL CUAL, sin mirar el diagrama.
 *
 * Todos los lectores (JSON hoy; XMI, SQL y la foto despues) producen esta
 * misma forma. Asi la parte dificil --cruzar con lo que ya existe, sugerir
 * tipos y roles, revisar-- se escribe una sola vez y no una por formato.
 *
 * Las clases se referencian por `clave`: el identificador que traiga el
 * archivo (el id de un XMI, el nombre de una tabla), no un UUID nuestro.
 */
public record ModeloLeido(String formato, List<ClaseLeida> clases, List<RelacionLeida> relaciones,
                          List<String> advertencias, Map<String, Posicion> posiciones) {

    /** Sin diagrama: SQL, JSON, o un XMI que trae solo el modelo. */
    public ModeloLeido(String formato, List<ClaseLeida> clases, List<RelacionLeida> relaciones,
                       List<String> advertencias) {
        this(formato, clases, relaciones, advertencias, Map.of());
    }

    /**
     * Donde estaba la clase en el diagrama del archivo (el de EA, o UML DI),
     * por `clave`. Coordenadas de la herramienta de origen, sin normalizar:
     * la revision las acomoda debajo de lo que ya esta dibujado.
     */
    public record Posicion(double x, double y, double ancho, double alto) { }

    /** `idExterno`: el identificador del archivo (por ejemplo el xmi:id de EA), o null (D-15, rebanada f). */
    public record ClaseLeida(String clave, String nombre, String estereotipo, boolean abstracta,
                             List<AtributoLeido> atributos, List<MetodoLeido> metodos, String idExterno) {
        public ClaseLeida(String clave, String nombre, String estereotipo, boolean abstracta,
                          List<AtributoLeido> atributos, List<MetodoLeido> metodos) {
            this(clave, nombre, estereotipo, abstracta, atributos, metodos, null);
        }
    }

    /**
     * @param tipoLeido       como venia escrito en el archivo (`varchar(50)`, `real`), o null
     * @param visibilidad     PUBLIC, PRIVATE, PROTECTED o PACKAGE, o null si el archivo no la dice
     * @param valorPorDefecto el valor inicial tal cual venia (`PENDIENTE`, `0.0`), o null
     * @param esEstatico      UML isStatic (de la clase, no de la instancia); false si el archivo no lo dice
     * @param soloLectura     UML isReadOnly; false si el archivo no lo dice
     */
    public record AtributoLeido(String nombre, String tipoLeido, boolean pk, boolean requerido, boolean unico,
                                boolean multivaluado, boolean derivado, boolean claveParcial,
                                String visibilidad, String valorPorDefecto, boolean esEstatico, boolean soloLectura,
                                String idExterno) {
        /** Con las marcas UML pero sin identificador externo (rebanada f: null). */
        public AtributoLeido(String nombre, String tipoLeido, boolean pk, boolean requerido, boolean unico,
                             boolean multivaluado, boolean derivado, boolean claveParcial,
                             String visibilidad, String valorPorDefecto, boolean esEstatico, boolean soloLectura) {
            this(nombre, tipoLeido, pk, requerido, unico, multivaluado, derivado, claveParcial,
                    visibilidad, valorPorDefecto, esEstatico, soloLectura, null);
        }

        /** Con visibilidad y valor por defecto pero sin las marcas UML isStatic e isReadOnly (rebanada c). */
        public AtributoLeido(String nombre, String tipoLeido, boolean pk, boolean requerido, boolean unico,
                             boolean multivaluado, boolean derivado, boolean claveParcial,
                             String visibilidad, String valorPorDefecto) {
            this(nombre, tipoLeido, pk, requerido, unico, multivaluado, derivado, claveParcial,
                    visibilidad, valorPorDefecto, false, false);
        }

        /** Los formatos que no traen visibilidad ni valor por defecto (SQL, JSON, ERD). */
        public AtributoLeido(String nombre, String tipoLeido, boolean pk, boolean requerido, boolean unico,
                             boolean multivaluado, boolean derivado, boolean claveParcial) {
            this(nombre, tipoLeido, pk, requerido, unico, multivaluado, derivado, claveParcial, null, null);
        }
    }

    /**
     * Una operacion UML, tal cual la trae el archivo (REGLA 6): no va a la
     * Entity ni al DDL, pero el Service generado la emite como stub.
     *
     * @param tipoRetorno "void" si la operacion no declara uno
     */
    /**
     * `visibilidad` es el nombre de {@code Visibility} (PUBLIC, PRIVATE, PROTECTED, PACKAGE) o null si el
     * archivo no la dice (el servidor aplica PUBLIC). `esEstatico` y `esAbstracto` son UML isStatic e isAbstract.
     */
    public record MetodoLeido(String nombre, String tipoRetorno, List<ParametroLeido> parametros,
                              String visibilidad, boolean esEstatico, boolean esAbstracto, String idExterno) {
        public MetodoLeido(String nombre, String tipoRetorno, List<ParametroLeido> parametros,
                           String visibilidad, boolean esEstatico, boolean esAbstracto) {
            this(nombre, tipoRetorno, parametros, visibilidad, esEstatico, esAbstracto, null);
        }

        public MetodoLeido(String nombre, String tipoRetorno, List<ParametroLeido> parametros) {
            this(nombre, tipoRetorno, parametros, null, false, false);
        }
    }

    /** `direccion` es in, out o inout; null o ausente se lee como in (D-15, rebanada d). */
    public record ParametroLeido(String nombre, String tipo, String direccion) {
        public ParametroLeido(String nombre, String tipo) { this(nombre, tipo, "in"); }
    }

    public record RelacionLeida(String claveOrigen, String claveDestino, RelationKind tipo, String nombre,
                                String multiplicidadOrigen, String multiplicidadDestino,
                                String rolOrigen, String rolDestino, boolean identificadora,
                                Boolean navegableOrigen, Boolean navegableDestino, String idExterno) {
        /** Sin navegabilidad ni identificador externo: null = sin especificar (rebanadas e y f). */
        public RelacionLeida(String claveOrigen, String claveDestino, RelationKind tipo, String nombre,
                             String multiplicidadOrigen, String multiplicidadDestino,
                             String rolOrigen, String rolDestino, boolean identificadora) {
            this(claveOrigen, claveDestino, tipo, nombre, multiplicidadOrigen, multiplicidadDestino,
                    rolOrigen, rolDestino, identificadora, null, null, null);
        }
    }
}
