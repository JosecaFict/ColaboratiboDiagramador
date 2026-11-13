-- Contrato UML 2.5.1 v1, rebanadas (e) y (f): navegabilidad de la relacion e identificador externo (D-15).
-- Aditiva: las filas existentes quedan en NULL, que es el valor por defecto (sin especificar / sin id externo).
-- La direccion de los parametros (rebanada d) vive dentro del JSONB uml_method.params y no necesita columna.
ALTER TABLE uml_relationship ADD COLUMN source_navigable BOOLEAN NULL;
ALTER TABLE uml_relationship ADD COLUMN target_navigable BOOLEAN NULL;
ALTER TABLE uml_class        ADD COLUMN external_id VARCHAR(255) NULL;
ALTER TABLE uml_attribute    ADD COLUMN external_id VARCHAR(255) NULL;
ALTER TABLE uml_method       ADD COLUMN external_id VARCHAR(255) NULL;
ALTER TABLE uml_relationship ADD COLUMN external_id VARCHAR(255) NULL;
