package com.uagrm.colabmodel.project;

import com.uagrm.colabmodel.modelcore.metamodel.ErKind;
import com.uagrm.colabmodel.modelcore.metamodel.InheritanceStrategy;
import com.uagrm.colabmodel.modelcore.metamodel.NotationView;
import com.uagrm.colabmodel.modelcore.metamodel.Participation;
import com.uagrm.colabmodel.modelcore.metamodel.RelationKind;
import com.uagrm.colabmodel.modelcore.metamodel.Visibility;

import java.util.List;
import java.util.UUID;

/**
 * Todo lo que un cliente necesita para dibujar el diagrama SIN re-aplicar el
 * historial completo de operaciones.
 *
 * Es un CONTRATO de lectura: su forma es la de los tipos de
 * `frontend/src/contracts/command.ts`. No se serializan las entidades JPA a
 * proposito: asi agregar una columna no cambia la API sin querer, y no se
 * filtran campos internos como `deleted_at`.
 *
 * ADR-008: la verdad son las tablas normalizadas. La tabla `diagram_snapshots`
 * (jsonb) es solo cache de lectura y todavia no hace falta: este endpoint lee
 * directo del metamodelo.
 */
public record DiagramSnapshot(
        UUID id,
        String name,
        long currentSeq,
        NotationView defaultView,
        List<Clase> classes,
        List<Relacion> relationships,
        List<Layout> layout
) {

    public record Clase(
            UUID id,
            UUID diagramId,
            String name,
            String stereotype,
            boolean isAbstract,
            boolean weak,
            ErKind erKind,
            InheritanceStrategy inheritanceStrategy,
            List<Atributo> attributes,
            /** Regla 6: viajan al cliente y al Service generado, nunca al DDL. */
            List<Metodo> methods,
            /** Identificador del archivo de origen (D-15, rebanada f); null si no vino de uno. */
            String externalId
    ) {
        public Clase(UUID id, UUID diagramId, String name, String stereotype, boolean isAbstract, boolean weak,
                     ErKind erKind, InheritanceStrategy inheritanceStrategy, List<Atributo> attributes,
                     List<Metodo> methods) {
            this(id, diagramId, name, stereotype, isAbstract, weak, erKind, inheritanceStrategy, attributes,
                    methods, null);
        }
    }

    public record Metodo(
            UUID id,
            UUID classId,
            String name,
            String returnType,
            List<Parametro> params,
            Visibility visibility,
            int ordinal,
            boolean isStatic,
            boolean isAbstract,
            String externalId
    ) {
        public Metodo(UUID id, UUID classId, String name, String returnType, List<Parametro> params,
                      Visibility visibility, int ordinal, boolean isStatic, boolean isAbstract) {
            this(id, classId, name, returnType, params, visibility, ordinal, isStatic, isAbstract, null);
        }
    }

    /** `direction` es in, out o inout; lo guardado antes de V15 no la trae y se lee como in (D-15, rebanada d). */
    public record Parametro(String name, String type, String direction) {
        public Parametro(String name, String type) { this(name, type, "in"); }
    }

    public record Atributo(
            UUID id,
            UUID classId,
            String name,
            String dataType,
            /** UML 2.5.1: una Property lleva visibilidad. Sin esto el canvas
             *  dibujaba "undefined" delante de cada atributo del snapshot. */
            Visibility visibility,
            Integer length,
            boolean pk,
            boolean required,
            boolean unique,
            int ordinal,
            boolean multivalued,
            boolean derived,
            boolean partialKey,
            UUID parentAttributeId,
            String defaultValue,
            java.math.BigDecimal minValue,
            java.math.BigDecimal maxValue,
            boolean isStatic,
            boolean readOnly,
            String externalId
    ) {
        public Atributo(UUID id, UUID classId, String name, String dataType, Visibility visibility, Integer length,
                        boolean pk, boolean required, boolean unique, int ordinal, boolean multivalued,
                        boolean derived, boolean partialKey, UUID parentAttributeId, String defaultValue,
                        java.math.BigDecimal minValue, java.math.BigDecimal maxValue, boolean isStatic,
                        boolean readOnly) {
            this(id, classId, name, dataType, visibility, length, pk, required, unique, ordinal, multivalued,
                    derived, partialKey, parentAttributeId, defaultValue, minValue, maxValue, isStatic, readOnly,
                    null);
        }
    }

    public record Relacion(
            UUID id,
            UUID diagramId,
            UUID sourceClassId,
            UUID targetClassId,
            RelationKind kind,
            String name,
            String sourceRole,
            String targetRole,
            String sourceMultiplicity,
            String targetMultiplicity,
            boolean identifying,
            Participation sourceParticipation,
            Participation targetParticipation,
            int degree,
            /** UML navegabilidad: true, false o null (sin especificar). D-15, rebanada e. */
            Boolean sourceNavigable,
            Boolean targetNavigable,
            String externalId
    ) {
        public Relacion(UUID id, UUID diagramId, UUID sourceClassId, UUID targetClassId, RelationKind kind,
                        String name, String sourceRole, String targetRole, String sourceMultiplicity,
                        String targetMultiplicity, boolean identifying, Participation sourceParticipation,
                        Participation targetParticipation, int degree) {
            this(id, diagramId, sourceClassId, targetClassId, kind, name, sourceRole, targetRole,
                    sourceMultiplicity, targetMultiplicity, identifying, sourceParticipation,
                    targetParticipation, degree, null, null, null);
        }
    }

    /** Solo entidades y relaciones. Los atributos se calculan en el cliente (ADR-006). */
    public record Layout(
            UUID elementId,
            double x,
            double y,
            double width,
            double height,
            /** Quiebres de la linea. Vacio = va recta. */
            List<Punto> waypoints
    ) {}

    public record Punto(double x, double y) {}
}
