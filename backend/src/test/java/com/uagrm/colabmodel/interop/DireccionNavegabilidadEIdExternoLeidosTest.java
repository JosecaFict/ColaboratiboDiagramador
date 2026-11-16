package com.uagrm.colabmodel.interop;

import com.uagrm.colabmodel.modelcore.metamodel.RelationKind;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/** DTO de importacion, rebanadas (d), (e) y (f): los constructores anteriores dejan los valores por defecto. */
class DireccionNavegabilidadEIdExternoLeidosTest {

    @Test
    void un_parametro_sin_direccion_es_in() {
        assertThat(new ModeloLeido.ParametroLeido("a", "int").direccion()).isEqualTo("in");
        assertThat(new ModeloLeido.ParametroLeido("a", "int", "out").direccion()).isEqualTo("out");
    }

    @Test
    void una_relacion_leida_con_el_constructor_anterior_no_dice_nada_de_navegabilidad_ni_de_id() {
        var r = new ModeloLeido.RelacionLeida("A", "B", RelationKind.ASSOCIATION, null, null, null, null, null, false);

        assertThat(r.navegableOrigen()).isNull();
        assertThat(r.navegableDestino()).isNull();
        assertThat(r.idExterno()).isNull();
    }

    @Test
    void clase_atributo_y_metodo_con_los_constructores_anteriores_no_traen_id_externo() {
        var metodo = new ModeloLeido.MetodoLeido("m", "void", List.of());
        var atributo = new ModeloLeido.AtributoLeido("a", "int", false, false, false, false, false, false);
        var clase = new ModeloLeido.ClaseLeida("C", "C", null, false, List.of(atributo), List.of(metodo));

        assertThat(metodo.idExterno()).isNull();
        assertThat(atributo.idExterno()).isNull();
        assertThat(clase.idExterno()).isNull();
    }

    @Test
    void la_propuesta_conserva_los_campos_nuevos_y_los_constructores_anteriores_los_dejan_en_null() {
        var rel = new PropuestaDeImportacion.RelacionPropuesta("A", "B", RelationKind.ASSOCIATION, null, null, null,
                null, null, false, true, false, "EAID_1");
        var vieja = new PropuestaDeImportacion.RelacionPropuesta("A", "B", RelationKind.ASSOCIATION, null, null, null,
                null, null, false);

        assertThat(rel.navegableOrigen()).isTrue();
        assertThat(rel.navegableDestino()).isFalse();
        assertThat(rel.idExterno()).isEqualTo("EAID_1");
        assertThat(vieja.navegableOrigen()).isNull();
        assertThat(new PropuestaDeImportacion.MetodoPropuesto("m", "void", List.of(), false).idExterno()).isNull();
    }
}
