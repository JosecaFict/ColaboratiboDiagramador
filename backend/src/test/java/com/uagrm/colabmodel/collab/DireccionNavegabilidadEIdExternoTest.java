package com.uagrm.colabmodel.collab;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.uagrm.colabmodel.modelcore.command.CommandRejectedException;
import com.uagrm.colabmodel.modelcore.command.RejectionReason;
import org.junit.jupiter.api.Test;

import java.util.UUID;

import static com.uagrm.colabmodel.modelcore.command.CommandType.*;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowableOfType;

/**
 * Contrato UML 2.5.1 v1, rebanadas (d), (e) y (f) (D-15, ADR-014 enmienda 2026-11-13):
 * direction de los parametros (V6), navegabilidad de la relacion (V7) e identificador externo (V8).
 */
class DireccionNavegabilidadEIdExternoTest {

    private static final ObjectMapper JSON = new ObjectMapper();

    private final ModeloEnMemoria d = new ModeloEnMemoria();

    private UUID clase(String nombre, String extra) {
        UUID id = UUID.randomUUID();
        d.applier.apply(d.comando(CREATE_CLASS, "{'classId':'%s','name':'%s'%s}".formatted(
                id, nombre, extra.isEmpty() ? "" : "," + extra)), d.ana);
        return id;
    }

    private UUID metodo(UUID clase, String extra) {
        UUID id = UUID.randomUUID();
        d.applier.apply(d.comando(ADD_METHOD, "{'methodId':'%s','classId':'%s','name':'buscar'%s}".formatted(
                id, clase, extra.isEmpty() ? "" : "," + extra)), d.ana);
        return id;
    }

    private UUID relacion(UUID origen, UUID destino, String kind, String extra) {
        UUID id = UUID.randomUUID();
        d.applier.apply(d.comando(CREATE_RELATION,
                "{'relationId':'%s','sourceClassId':'%s','targetClassId':'%s','kind':'%s'%s}".formatted(
                        id, origen, destino, kind, extra.isEmpty() ? "" : "," + extra)), d.ana);
        return id;
    }

    private CommandRejectedException rechazo(org.assertj.core.api.ThrowableAssert.ThrowingCallable accion) {
        var e = catchThrowableOfType(accion, CommandRejectedException.class);
        assertThat(e).isNotNull();
        assertThat(e.getReason()).isEqualTo(RejectionReason.INVALID);
        return e;
    }

    private JsonNode params(UUID metodo) throws Exception {
        return JSON.readTree(d.metodos.get(metodo).getParams());
    }

    // ------------------------------------------------------------- (d) direction, V6

    @Test
    void un_parametro_sin_direccion_queda_en_in() throws Exception {
        UUID m = metodo(clase("Libro", ""), "'params':[{'name':'isbn','type':'string'}]");

        assertThat(params(m).get(0).path("direction").asText()).isEqualTo("in");
    }

    @Test
    void in_out_e_inout_se_aceptan_sin_distinguir_mayusculas_y_se_guardan_en_minuscula() throws Exception {
        UUID m = metodo(clase("Libro", ""), "'params':[{'name':'a','type':'int','direction':'IN'},"
                + "{'name':'b','type':'int','direction':'Out'},{'name':'c','type':'int','direction':'inout'}]");

        assertThat(params(m)).extracting(p -> p.path("direction").asText()).containsExactly("in", "out", "inout");
    }

    @Test
    void return_no_existe_como_direccion_y_se_rechaza() {
        UUID c = clase("Libro", "");

        rechazo(() -> metodo(c, "'params':[{'name':'a','type':'int','direction':'return'}]"));
    }

    @Test
    void una_direccion_inventada_o_que_no_es_texto_se_rechaza() {
        UUID c = clase("Libro", "");

        rechazo(() -> metodo(c, "'params':[{'name':'a','type':'int','direction':'afuera'}]"));
        rechazo(() -> metodo(c, "'params':[{'name':'a','type':'int','direction':1}]"));
    }

    @Test
    void un_rechazo_por_direccion_no_deja_el_metodo_a_medio_cambiar() throws Exception {
        UUID m = metodo(clase("Libro", ""), "'params':[{'name':'a','type':'int','direction':'out'}]");

        rechazo(() -> d.applier.apply(d.comando(UPDATE_METHOD,
                "{'methodId':'%s','name':'otro','params':[{'name':'a','type':'int','direction':'x'}]}".formatted(m)),
                d.ana));

        assertThat(d.metodos.get(m).getName()).isEqualTo("buscar");
        assertThat(params(m).get(0).path("direction").asText()).isEqualTo("out");
    }

    @Test
    void actualizar_el_metodo_cambia_la_direccion_y_deshacer_la_devuelve() throws Exception {
        UUID m = metodo(clase("Libro", ""), "'params':[{'name':'a','type':'int','direction':'in'}]");

        var editado = d.applier.apply(d.comando(UPDATE_METHOD,
                "{'methodId':'%s','params':[{'name':'a','type':'int','direction':'inout'}]}".formatted(m)), d.ana);
        assertThat(params(m).get(0).path("direction").asText()).isEqualTo("inout");

        d.applier.apply(d.deshacer(UPDATE_METHOD,
                "{'methodId':'%s','params':[{'name':'a','type':'int','direction':'in'}]}".formatted(m),
                editado.opId(), "{'params':[{'name':'a','type':'int','direction':'inout'}]}"), d.ana);
        assertThat(params(m).get(0).path("direction").asText()).isEqualTo("in");
    }

    @Test
    void deshacer_con_una_direccion_que_otro_cambio_despues_es_STALE() {
        UUID m = metodo(clase("Libro", ""), "'params':[{'name':'a','type':'int','direction':'in'}]");
        var mio = d.applier.apply(d.comando(UPDATE_METHOD,
                "{'methodId':'%s','params':[{'name':'a','type':'int','direction':'out'}]}".formatted(m)), d.ana);
        d.applier.apply(d.comando(UPDATE_METHOD,
                "{'methodId':'%s','params':[{'name':'a','type':'int','direction':'inout'}]}".formatted(m)), d.beto);

        var e = catchThrowableOfType(() -> d.applier.apply(d.deshacer(UPDATE_METHOD,
                "{'methodId':'%s','params':[{'name':'a','type':'int','direction':'in'}]}".formatted(m), mio.opId(),
                "{'params':[{'name':'a','type':'int','direction':'out'}]}"), d.ana), CommandRejectedException.class);

        assertThat(e).isNotNull();
        assertThat(e.getReason()).isEqualTo(RejectionReason.STALE);
    }

    @Test
    void un_deshacer_que_viene_de_un_cliente_sin_direccion_no_da_STALE_si_el_guardado_no_la_tenia() {
        // Un metodo guardado antes de V15: params sin "direction". El cliente viejo manda esperado sin ella,
        // el nuevo manda in; ambos coinciden con lo vigente.
        UUID m = metodo(clase("Libro", ""), "'params':[{'name':'a','type':'int'}]");
        d.metodos.get(m).setParams("[{\"name\":\"a\",\"type\":\"int\"}]");

        var e1 = d.applier.apply(d.comando(UPDATE_METHOD, "{'methodId':'%s','name':'x'}".formatted(m)), d.ana);
        d.applier.apply(d.deshacer(UPDATE_METHOD, "{'methodId':'%s','name':'buscar'}".formatted(m), e1.opId(),
                "{'name':'x'}"), d.ana);
        var e2 = d.applier.apply(d.comando(UPDATE_METHOD, "{'methodId':'%s','name':'y'}".formatted(m)), d.ana);
        d.applier.apply(d.deshacer(UPDATE_METHOD, "{'methodId':'%s','name':'x'}".formatted(m), e2.opId(),
                "{'name':'y','params':[{'name':'a','type':'int','direction':'in'}]}"), d.ana);

        assertThat(d.metodos.get(m).getName()).isEqualTo("x");
    }

    // ------------------------------------------------------------- (e) navegabilidad, V7

    @Test
    void sin_navegabilidad_una_relacion_queda_sin_especificar() {
        UUID r = relacion(clase("A", ""), clase("B", ""), "ASSOCIATION", "");

        assertThat(d.relaciones.get(r).getSourceNavigable()).isNull();
        assertThat(d.relaciones.get(r).getTargetNavigable()).isNull();
    }

    @Test
    void true_false_y_null_se_guardan_y_ambos_extremos_en_false_es_valido() {
        UUID a = clase("A", ""), b = clase("B", "");
        UUID uno = relacion(a, b, "ASSOCIATION", "'sourceNavigable':false,'targetNavigable':true");
        UUID otro = relacion(a, b, "AGGREGATION", "'sourceNavigable':false,'targetNavigable':false");

        assertThat(d.relaciones.get(uno).getSourceNavigable()).isFalse();
        assertThat(d.relaciones.get(uno).getTargetNavigable()).isTrue();
        assertThat(d.relaciones.get(otro).getSourceNavigable()).isFalse();
        assertThat(d.relaciones.get(otro).getTargetNavigable()).isFalse();
    }

    @Test
    void la_navegabilidad_que_no_es_booleana_se_rechaza() {
        UUID a = clase("A", ""), b = clase("B", "");

        rechazo(() -> relacion(a, b, "ASSOCIATION", "'sourceNavigable':'si'"));
        rechazo(() -> relacion(a, b, "ASSOCIATION", "'targetNavigable':1"));
    }

    @Test
    void generalizacion_y_realizacion_no_tienen_navegabilidad() {
        UUID a = clase("A", ""), b = clase("B", ""), i = clase("Pagable", "'stereotype':'interface'");

        rechazo(() -> relacion(a, b, "GENERALIZATION", "'targetNavigable':true"));
        rechazo(() -> relacion(a, i, "REALIZATION", "'sourceNavigable':false"));
        // en el borde: null explicito si se acepta
        UUID ok = relacion(a, i, "REALIZATION", "'sourceNavigable':null,'targetNavigable':null");
        assertThat(d.relaciones.get(ok).getTargetNavigable()).isNull();
    }

    @Test
    void actualizar_cambia_solo_el_extremo_que_viene_y_null_vuelve_a_sin_especificar() {
        UUID r = relacion(clase("A", ""), clase("B", ""), "ASSOCIATION", "'sourceNavigable':true");

        d.applier.apply(d.comando(UPDATE_RELATION, "{'relationId':'%s','targetNavigable':false}".formatted(r)), d.ana);
        assertThat(d.relaciones.get(r).getSourceNavigable()).isTrue();
        assertThat(d.relaciones.get(r).getTargetNavigable()).isFalse();

        d.applier.apply(d.comando(UPDATE_RELATION, "{'relationId':'%s','sourceNavigable':null}".formatted(r)), d.ana);
        assertThat(d.relaciones.get(r).getSourceNavigable()).isNull();
        assertThat(d.relaciones.get(r).getTargetNavigable()).isFalse();
    }

    @Test
    void pasar_a_generalizacion_una_relacion_con_navegabilidad_se_rechaza_y_no_cambia_nada() {
        UUID r = relacion(clase("A", ""), clase("B", ""), "ASSOCIATION", "'targetNavigable':true");

        rechazo(() -> d.applier.apply(d.comando(UPDATE_RELATION,
                "{'relationId':'%s','kind':'GENERALIZATION'}".formatted(r)), d.ana));
        assertThat(d.relaciones.get(r).getKind().name()).isEqualTo("ASSOCIATION");

        // quitando la navegabilidad en el mismo comando si pasa
        d.applier.apply(d.comando(UPDATE_RELATION,
                "{'relationId':'%s','kind':'GENERALIZATION','targetNavigable':null}".formatted(r)), d.ana);
        assertThat(d.relaciones.get(r).getKind().name()).isEqualTo("GENERALIZATION");
    }

    @Test
    void editar_y_deshacer_la_navegabilidad_la_devuelve_y_otro_cambio_da_STALE() {
        UUID r = relacion(clase("A", ""), clase("B", ""), "ASSOCIATION", "");

        var mio = d.applier.apply(d.comando(UPDATE_RELATION,
                "{'relationId':'%s','sourceNavigable':true}".formatted(r)), d.ana);
        d.applier.apply(d.deshacer(UPDATE_RELATION, "{'relationId':'%s','sourceNavigable':null}".formatted(r),
                mio.opId(), "{'sourceNavigable':true}"), d.ana);
        assertThat(d.relaciones.get(r).getSourceNavigable()).isNull();

        var otra = d.applier.apply(d.comando(UPDATE_RELATION,
                "{'relationId':'%s','sourceNavigable':true}".formatted(r)), d.ana);
        d.applier.apply(d.comando(UPDATE_RELATION, "{'relationId':'%s','sourceNavigable':false}".formatted(r)), d.beto);
        var e = catchThrowableOfType(() -> d.applier.apply(d.deshacer(UPDATE_RELATION,
                "{'relationId':'%s','sourceNavigable':null}".formatted(r), otra.opId(),
                "{'sourceNavigable':true}"), d.ana), CommandRejectedException.class);
        assertThat(e).isNotNull();
        assertThat(e.getReason()).isEqualTo(RejectionReason.STALE);
    }

    // ------------------------------------------------------------- (f) externalId, V8

    @Test
    void el_identificador_externo_se_guarda_en_las_cuatro_entidades_y_se_recorta() {
        UUID c = clase("Libro", "'externalId':'  EAID_1  '");
        UUID otra = clase("Autor", "");
        UUID a = UUID.randomUUID();
        d.applier.apply(d.comando(ADD_ATTRIBUTE,
                "{'attributeId':'%s','classId':'%s','name':'titulo','externalId':'EAID_2'}".formatted(a, c)), d.ana);
        UUID m = metodo(c, "'externalId':'EAID_3'");
        UUID r = relacion(c, otra, "ASSOCIATION", "'externalId':'EAID_4'");

        assertThat(d.clases.get(c).getExternalId()).isEqualTo("EAID_1");
        assertThat(d.atributos.get(a).getExternalId()).isEqualTo("EAID_2");
        assertThat(d.metodos.get(m).getExternalId()).isEqualTo("EAID_3");
        assertThat(d.relaciones.get(r).getExternalId()).isEqualTo("EAID_4");
        assertThat(d.clases.get(otra).getExternalId()).isNull();
    }

    @Test
    void vacio_o_solo_espacios_es_null_y_255_caracteres_es_el_borde_que_se_acepta() {
        UUID vacio = clase("A", "'externalId':'   '");
        UUID justo = clase("B", "'externalId':'" + "x".repeat(255) + "'");

        assertThat(d.clases.get(vacio).getExternalId()).isNull();
        assertThat(d.clases.get(justo).getExternalId()).hasSize(255);
    }

    @Test
    void mas_de_255_caracteres_o_algo_que_no_es_texto_se_rechaza() {
        UUID c = clase("Libro", "");

        rechazo(() -> clase("A", "'externalId':'" + "x".repeat(256) + "'"));
        rechazo(() -> clase("B", "'externalId':42"));
        rechazo(() -> metodo(c, "'externalId':true"));
    }

    @Test
    void el_identificador_externo_no_se_edita() {
        UUID c = clase("Libro", "");
        UUID a = UUID.randomUUID();
        d.applier.apply(d.comando(ADD_ATTRIBUTE, "{'attributeId':'%s','classId':'%s','name':'t'}".formatted(a, c)), d.ana);
        UUID m = metodo(c, "");
        UUID r = relacion(c, clase("Autor", ""), "ASSOCIATION", "");

        rechazo(() -> d.applier.apply(d.comando(UPDATE_ATTRIBUTE,
                "{'attributeId':'%s','externalId':'X'}".formatted(a)), d.ana));
        rechazo(() -> d.applier.apply(d.comando(UPDATE_METHOD,
                "{'methodId':'%s','externalId':'X'}".formatted(m)), d.ana));
        rechazo(() -> d.applier.apply(d.comando(UPDATE_RELATION,
                "{'relationId':'%s','externalId':'X'}".formatted(r)), d.ana));
        assertThat(d.atributos.get(a).getExternalId()).isNull();
    }

    @Test
    void quitar_y_deshacer_conserva_el_identificador_externo() {
        UUID c = clase("Libro", "");
        UUID m = metodo(c, "'externalId':'EAID_9','params':[{'name':'a','type':'int','direction':'out'}]");
        String agregar = "{'methodId':'%s','classId':'%s','name':'buscar','externalId':'EAID_9',"
                .formatted(m, c) + "'params':[{'name':'a','type':'int','direction':'out'}]}";

        var quitado = d.applier.apply(d.comando(REMOVE_METHOD, "{'methodId':'%s'}".formatted(m)), d.ana);
        d.applier.apply(d.deshacer(ADD_METHOD, agregar, quitado.opId(), "{'existe':false}"), d.ana);

        assertThat(d.metodos.get(m).getExternalId()).isEqualTo("EAID_9");
        assertThat(d.metodos.get(m).getParams()).contains("\"direction\":\"out\"");
    }

    @Test
    void un_diagrama_anterior_sin_ninguno_de_los_campos_sigue_funcionando() {
        UUID c = clase("Libro", "");
        UUID m = metodo(c, "'params':[{'name':'a','type':'int'}]");

        d.applier.apply(d.comando(UPDATE_METHOD, "{'methodId':'%s','name':'otro'}".formatted(m)), d.ana);

        assertThat(d.metodos.get(m).getName()).isEqualTo("otro");
        assertThat(d.clases.get(c).getExternalId()).isNull();
    }
}
