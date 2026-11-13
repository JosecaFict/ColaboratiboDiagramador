package com.uagrm.colabmodel.interop;

import static com.uagrm.colabmodel.interop.EscritorXmiInterfazTest.atributo;
import static com.uagrm.colabmodel.interop.EscritorXmiInterfazTest.clase;
import static com.uagrm.colabmodel.interop.EscritorXmiInterfazTest.metodo;
import static com.uagrm.colabmodel.interop.EscritorXmiInterfazTest.referenciasRotas;
import static com.uagrm.colabmodel.interop.EscritorXmiInterfazTest.relacion;
import static org.assertj.core.api.Assertions.assertThat;

import com.uagrm.colabmodel.modelcore.metamodel.RelationKind;
import com.uagrm.colabmodel.modelcore.metamodel.UmlAttribute;
import com.uagrm.colabmodel.modelcore.metamodel.UmlClass;
import com.uagrm.colabmodel.modelcore.metamodel.UmlMethod;
import com.uagrm.colabmodel.modelcore.metamodel.UmlRelationship;
import java.util.List;
import java.util.UUID;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.MethodSource;
import org.w3c.dom.Document;

/**
 * Revision de Juan sobre la ronda 2 (S1 y S2). S2: la navegabilidad de una asociacion tiene que sobrevivir a
 * `EscritorXmi` -> `LectorXmi`, en los dos perfiles, sin cambiar los extremos, los roles ni las multiplicidades.
 * El perfil EA las expresa todas (`Navigable`, `Non-Navigable`, `Unspecified` por extremo). El estandar solo
 * puede decir «este extremo esta en navigableOwnedEnd»: lo que no cabe se declara como perdida. S1: un tipo que es
 * una clase con `externalId` apunta a su `xmi:id` real.
 */
class EscritorXmiNavegabilidadIdaYVueltaTest {

    private static final UUID PEDIDO = UUID.fromString("b0000000-0000-4000-8000-000000000002");
    private static final UUID CLIENTE = UUID.fromString("b0000000-0000-4000-8000-000000000001");

    private static final Boolean T = Boolean.TRUE;
    private static final Boolean F = Boolean.FALSE;

    /** {origen, destino, origen leido en ESTANDAR, destino leido en ESTANDAR, ¿se declara perdida en ESTANDAR?} */
    static Stream<Arguments> combinaciones() {
        return Stream.of(
                Arguments.of(null, null, null, null, false),
                Arguments.of(T, T, T, T, false),
                Arguments.of(T, F, T, F, false),
                Arguments.of(F, T, F, T, false),
                // UML estandar no distingue «ninguno navegable» de «sin especificar»: vuelve sin especificar.
                Arguments.of(F, F, null, null, true),
                // Un solo extremo sin especificar: el otro, si es navegable, deja al primero como no navegable.
                Arguments.of(null, T, F, T, true),
                Arguments.of(T, null, T, F, true),
                Arguments.of(F, null, null, null, true),
                Arguments.of(null, F, null, null, true));
    }

    private static EscritorXmiInterfazTest.Modelo modelo(Boolean s, Boolean t) {
        UmlRelationship r = relacion(1, PEDIDO, CLIENTE, RelationKind.ASSOCIATION, "hace");
        r.setSourceRole("comprador");
        r.setTargetRole("vendedor");
        r.setSourceMultiplicity("0..*");
        r.setTargetMultiplicity("1");
        r.setSourceNavigable(s);
        r.setTargetNavigable(t);
        return new EscritorXmiInterfazTest.Modelo(
                List.of(clase(PEDIDO, "Pedido", null, false), clase(CLIENTE, "Cliente", null, false)),
                List.of(), List.of(), List.of(r));
    }

    @ParameterizedTest
    @MethodSource("combinaciones")
    void el_perfil_ea_conserva_la_navegabilidad_exacta(Boolean s, Boolean t, Boolean leidoS, Boolean leidoT,
                                                       boolean perdida) {
        EscritorXmi.Exportado e = modelo(s, t).exportar(EscritorXmi.Perfil.ENTERPRISE_ARCHITECT);

        verificar(e, s, t);
        assertThat(e.perdidas()).noneMatch(p -> p.contains("navegable"));
    }

    @ParameterizedTest
    @MethodSource("combinaciones")
    void el_perfil_estandar_conserva_lo_que_uml_puede_decir_y_declara_el_resto(Boolean s, Boolean t, Boolean leidoS,
                                                                              Boolean leidoT, boolean perdida) {
        EscritorXmi.Exportado e = modelo(s, t).exportar(EscritorXmi.Perfil.ESTANDAR);

        verificar(e, leidoS, leidoT);
        assertThat(e.perdidas().stream().anyMatch(p -> p.contains("UML estandar no distingue"))).isEqualTo(perdida);
    }

    /** Lee el archivo y comprueba navegabilidad, sentido, roles y multiplicidades. */
    private static void verificar(EscritorXmi.Exportado e, Boolean origen, Boolean destino) {
        ModeloLeido leido = new LectorXmi().leer(e.xmi());
        assertThat(leido.relaciones()).hasSize(1);
        ModeloLeido.RelacionLeida r = leido.relaciones().get(0);
        assertThat(nombreDe(leido, r.claveOrigen())).isEqualTo("Pedido");
        assertThat(nombreDe(leido, r.claveDestino())).isEqualTo("Cliente");
        assertThat(r.nombre()).isEqualTo("hace");
        assertThat(r.rolOrigen()).isEqualTo("comprador");
        assertThat(r.rolDestino()).isEqualTo("vendedor");
        assertThat(r.multiplicidadOrigen()).isEqualTo("0..*");
        assertThat(r.multiplicidadDestino()).isEqualTo("1");
        assertThat(r.navegableOrigen()).as("navegable origen").isEqualTo(origen);
        assertThat(r.navegableDestino()).as("navegable destino").isEqualTo(destino);
    }

    private static String nombreDe(ModeloLeido m, String clave) {
        return m.clases().stream().filter(c -> c.clave().equals(clave)).findFirst().orElseThrow().nombre();
    }

    // ============================================================ S1 · tipos que son clases con externalId

    @ParameterizedTest
    @EnumSource(EscritorXmi.Perfil.class)
    void un_tipo_que_es_una_clase_con_external_id_apunta_a_su_xmi_id_real(EscritorXmi.Perfil perfil) {
        String externo = "EAID_AAAA1111_2222_4333_8444_555555555555";
        UmlClass autor = clase(CLIENTE, "Autor", null, false);
        autor.setExternalId(externo);
        UmlClass libro = clase(PEDIDO, "Libro", null, false);
        UmlAttribute escritor = atributo(1, PEDIDO, "escritor", "Autor", false);
        UmlMethod coautor = metodo(1, PEDIDO, "coautor", "Autor", "[{\"name\":\"de\",\"type\":\"Autor\"}]");
        var modelo = new EscritorXmiInterfazTest.Modelo(List.of(autor, libro), List.of(escritor), List.of(coautor),
                List.of());
        EscritorXmi.Exportado e = modelo.exportar(perfil);
        Document doc = EscritorXmiInterfazTest.parsear(e.xmi());

        assertThat(referenciasRotas(doc)).isEmpty();
        String xml = new String(e.xmi(), java.nio.charset.StandardCharsets.UTF_8);
        String generado = perfil == EscritorXmi.Perfil.ENTERPRISE_ARCHITECT
                ? "EAID_B0000000_0000_4000_8000_000000000001" : "cb0000000-0000-4000-8000-000000000001";
        assertThat(xml).as("nadie referencia el id generado de la clase").doesNotContain("\"" + generado + "\"");
        // El atributo, el parametro y el retorno usan el id externo.
        assertThat(xml.split("\"" + externo + "\"", -1).length - 1).isGreaterThanOrEqualTo(4);
    }

    @Test
    void sin_external_id_el_tipo_de_clase_sigue_apuntando_al_id_generado() {
        UmlClass autor = clase(CLIENTE, "Autor", null, false);
        UmlClass libro = clase(PEDIDO, "Libro", null, false);
        var modelo = new EscritorXmiInterfazTest.Modelo(List.of(autor, libro),
                List.of(atributo(1, PEDIDO, "escritor", "Autor", false)), List.of(), List.of());
        for (EscritorXmi.Perfil perfil : EscritorXmi.Perfil.values()) {
            assertThat(referenciasRotas(EscritorXmiInterfazTest.parsear(modelo.exportar(perfil).xmi()))).isEmpty();
        }
    }
}
