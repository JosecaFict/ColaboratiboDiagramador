package com.uagrm.colabmodel.interop;

import com.uagrm.colabmodel.modelcore.metamodel.RelationKind;
import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Contrato UML 2.5.1 v1, rebanadas (d), (e) y (f), lado importacion (ADR-014, enmienda D-15):
 * `direction` del parametro, navegabilidad de cada extremo e identificador externo de cada elemento.
 *
 * Los exports reales de EA del repositorio traen: `direction="in"` y `"return"` en `ownedParameter`; la navegabilidad
 * del conector como `Navigable=Navigable|Non-Navigable|Unspecified` en el `<style>` de cada extremo; y el `xmi:id`
 * `EAID_...`. NINGUNO trae `out` ni `inout`, ni una asociacion UML 2 con `navigableOwnedEnd`: esas formas son las de
 * la especificacion y quedan como hipotesis hasta la tanda 3 en EA real.
 */
class LectorXmiDireccionNavegabilidadIdTest {

    private static ModeloLeido leerUml2(String cuerpo) {
        return new LectorXmi().leer(("""
                <?xml version="1.0" encoding="UTF-8"?>
                <xmi:XMI xmi:version="2.1" xmlns:xmi="http://schema.omg.org/spec/XMI/2.1" xmlns:uml="http://schema.omg.org/spec/UML/2.1">
                  <uml:Model xmi:type="uml:Model" xmi:id="M" name="M">
                """ + cuerpo + """
                  </uml:Model>
                </xmi:XMI>
                """).getBytes(StandardCharsets.UTF_8));
    }

    private static ModeloLeido.ClaseLeida clase(ModeloLeido m, String nombre) {
        return CorpusEnterpriseArchitectTest.clase(m, nombre);
    }

    // ================================================================= (d) direction

    @Test
    void direction_in_out_inout_se_lee_y_return_sigue_siendo_el_retorno() {
        ModeloLeido m = leerUml2("""
                <packagedElement xmi:type="uml:Class" xmi:id="C1" name="Servicio">
                  <ownedOperation xmi:id="O1" name="copiar">
                    <ownedParameter xmi:id="P1" name="origen" direction="in"/>
                    <ownedParameter xmi:id="P2" name="destino" direction="OUT"/>
                    <ownedParameter xmi:id="P3" name="buffer" direction="inout"/>
                    <ownedParameter xmi:id="P4" name="sinDireccion"/>
                    <ownedParameter xmi:id="P5" name="retorno" direction="return"/>
                  </ownedOperation>
                </packagedElement>
                """);
        ModeloLeido.MetodoLeido copiar = clase(m, "Servicio").metodos().get(0);
        assertThat(copiar.parametros()).extracting(ModeloLeido.ParametroLeido::nombre,
                        ModeloLeido.ParametroLeido::direccion)
                .containsExactly(org.assertj.core.groups.Tuple.tuple("origen", "in"),
                        org.assertj.core.groups.Tuple.tuple("destino", "out"),
                        org.assertj.core.groups.Tuple.tuple("buffer", "inout"),
                        org.assertj.core.groups.Tuple.tuple("sinDireccion", "in"));
    }

    @Test
    void uml1_dice_la_direccion_con_kind() {
        ModeloLeido m = new LectorXmi().leer("""
                <?xml version="1.0" encoding="UTF-8"?>
                <XMI xmi.version="1.1" xmlns:UML="omg.org/UML1.3">
                  <XMI.content>
                    <UML:Model name="M" xmi.id="MX">
                      <UML:Namespace.ownedElement>
                        <UML:Class name="Util" xmi.id="C1" visibility="public">
                          <UML:Classifier.feature>
                            <UML:Operation name="f" xmi.id="O1" visibility="public">
                              <UML:BehavioralFeature.parameter>
                                <UML:Parameter name="a" kind="in" xmi.id="P1"/>
                                <UML:Parameter name="b" kind="out" xmi.id="P2"/>
                                <UML:Parameter name="c" kind="inout" xmi.id="P3"/>
                                <UML:Parameter name="r" kind="return" xmi.id="P4"/>
                              </UML:BehavioralFeature.parameter>
                            </UML:Operation>
                          </UML:Classifier.feature>
                        </UML:Class>
                      </UML:Namespace.ownedElement>
                    </UML:Model>
                  </XMI.content>
                </XMI>
                """.getBytes(StandardCharsets.UTF_8));
        assertThat(clase(m, "Util").metodos().get(0).parametros())
                .extracting(ModeloLeido.ParametroLeido::nombre, ModeloLeido.ParametroLeido::direccion)
                .containsExactly(org.assertj.core.groups.Tuple.tuple("a", "in"),
                        org.assertj.core.groups.Tuple.tuple("b", "out"),
                        org.assertj.core.groups.Tuple.tuple("c", "inout"));
    }

    @Test
    void un_export_real_de_ea_trae_los_parametros_en_in() {
        ModeloLeido m = CorpusEnterpriseArchitectTest.leer(CorpusEnterpriseArchitectTest.XMI21);
        assertThat(m.clases()).flatExtracting(ModeloLeido.ClaseLeida::metodos)
                .flatExtracting(ModeloLeido.MetodoLeido::parametros).isNotEmpty()
                .allSatisfy(p -> assertThat(p.direccion()).as(p.nombre()).isEqualTo("in"));
    }

    // ============================================================= (e) navegabilidad

    private static final String ASOC_UML2 = """
            <packagedElement xmi:type="uml:Class" xmi:id="A" name="Cliente">
              %s
            </packagedElement>
            <packagedElement xmi:type="uml:Class" xmi:id="B" name="Pedido"/>
            <packagedElement xmi:type="uml:Association" xmi:id="R" name="realiza" %s>
              <memberEnd xmi:idref="RA"/><memberEnd xmi:idref="RB"/>
              %s
            </packagedElement>
            """;

    @Test
    void uml2_un_extremo_dentro_de_una_clase_es_navegable_y_el_ownedEnd_de_la_asociacion_no() {
        // `pedidos` (tipo Pedido) lo posee Cliente: se navega hacia Pedido. El otro extremo (tipo Cliente) es un
        // ownedEnd de la asociacion: no navegable.
        ModeloLeido m = leerUml2(ASOC_UML2.formatted(
                "<ownedAttribute xmi:type=\"uml:Property\" xmi:id=\"RB\" name=\"pedidos\" type=\"B\" association=\"R\"/>",
                "", "<ownedEnd xmi:type=\"uml:Property\" xmi:id=\"RA\" type=\"A\" association=\"R\"/>"));
        assertThat(m.relaciones()).singleElement().satisfies(r -> {
            assertThat(m.clases().stream().filter(c -> c.clave().equals(r.claveDestino())).findFirst().orElseThrow()
                    .nombre()).isEqualTo("Pedido");
            assertThat(r.navegableDestino()).isTrue();
            assertThat(r.navegableOrigen()).isFalse();
        });
    }

    @Test
    void uml2_navigableOwnedEnd_hace_navegable_al_extremo_y_el_otro_ownedEnd_queda_no_navegable() {
        ModeloLeido m = leerUml2(ASOC_UML2.formatted("", "navigableOwnedEnd=\"RB\"",
                "<ownedEnd xmi:type=\"uml:Property\" xmi:id=\"RA\" type=\"A\" association=\"R\"/>"
                        + "<ownedEnd xmi:type=\"uml:Property\" xmi:id=\"RB\" type=\"B\" association=\"R\"/>"));
        assertThat(m.relaciones()).singleElement().satisfies(r -> {
            assertThat(r.navegableDestino()).isTrue();
            assertThat(r.navegableOrigen()).isFalse();
        });
    }

    @Test
    void uml2_con_los_dos_extremos_como_ownedEnd_y_ninguno_en_navigableOwnedEnd_no_declara_nada() {
        ModeloLeido m = leerUml2(ASOC_UML2.formatted("", "",
                "<ownedEnd xmi:type=\"uml:Property\" xmi:id=\"RA\" type=\"A\" association=\"R\"/>"
                        + "<ownedEnd xmi:type=\"uml:Property\" xmi:id=\"RB\" type=\"B\" association=\"R\"/>"));
        assertThat(m.relaciones()).singleElement().satisfies(r -> {
            assertThat(r.navegableOrigen()).isNull();
            assertThat(r.navegableDestino()).isNull();
        });
    }

    @Test
    void sin_nada_de_navegabilidad_ni_ownedEnd_el_valor_es_null_y_la_generalizacion_nunca_lo_tiene() {
        ModeloLeido m = leerUml2("""
                <packagedElement xmi:type="uml:Class" xmi:id="A" name="Padre"/>
                <packagedElement xmi:type="uml:Class" xmi:id="B" name="Hija">
                  <generalization xmi:type="uml:Generalization" xmi:id="G" general="A"/>
                </packagedElement>
                """);
        assertThat(m.relaciones()).singleElement().satisfies(r -> {
            assertThat(r.tipo()).isEqualTo(RelationKind.GENERALIZATION);
            assertThat(r.navegableOrigen()).isNull();
            assertThat(r.navegableDestino()).isNull();
        });
    }

    @Test
    void uml1_lee_isNavigable_de_cada_extremo() {
        ModeloLeido m = new LectorXmi().leer("""
                <?xml version="1.0" encoding="UTF-8"?>
                <XMI xmi.version="1.1" xmlns:UML="omg.org/UML1.3">
                  <XMI.content>
                    <UML:Model name="M" xmi.id="MX">
                      <UML:Namespace.ownedElement>
                        <UML:Class name="Cliente" xmi.id="A" visibility="public"/>
                        <UML:Class name="Pedido" xmi.id="B" visibility="public"/>
                        <UML:Association name="realiza" xmi.id="R">
                          <UML:Association.connection>
                            <UML:AssociationEnd xmi.id="RA" isNavigable="false" aggregation="none"><UML:AssociationEnd.participant><UML:Class xmi.idref="A"/></UML:AssociationEnd.participant></UML:AssociationEnd>
                            <UML:AssociationEnd xmi.id="RB" isNavigable="true" aggregation="none"><UML:AssociationEnd.participant><UML:Class xmi.idref="B"/></UML:AssociationEnd.participant></UML:AssociationEnd>
                          </UML:Association.connection>
                        </UML:Association>
                      </UML:Namespace.ownedElement>
                    </UML:Model>
                  </XMI.content>
                </XMI>
                """.getBytes(StandardCharsets.UTF_8));
        assertThat(m.relaciones()).singleElement().satisfies(r -> {
            assertThat(r.navegableDestino()).isTrue();
            assertThat(r.navegableOrigen()).isFalse();
        });
    }

    @Test
    void el_conector_de_ea_dice_la_navegabilidad_en_el_style_de_cada_extremo() {
        String ea = """
                <packagedElement xmi:type="uml:Class" xmi:id="A" name="Cliente"/>
                <packagedElement xmi:type="uml:Class" xmi:id="B" name="Pedido"/>
                <packagedElement xmi:type="uml:Class" xmi:id="D" name="Otro"/>
                <packagedElement xmi:type="uml:Association" xmi:id="R" name="realiza">
                  <memberEnd xmi:idref="R_src"/><memberEnd xmi:idref="R_dst"/>
                  <ownedEnd xmi:type="uml:Property" xmi:id="R_src" type="A" association="R"/>
                  <ownedEnd xmi:type="uml:Property" xmi:id="R_dst" type="B" association="R"/>
                </packagedElement>
                <packagedElement xmi:type="uml:Association" xmi:id="S" name="usa">
                  <memberEnd xmi:idref="S_src"/><memberEnd xmi:idref="S_dst"/>
                  <ownedEnd xmi:type="uml:Property" xmi:id="S_src" type="B" association="S"/>
                  <ownedEnd xmi:type="uml:Property" xmi:id="S_dst" type="D" association="S"/>
                </packagedElement>
                </uml:Model>
                <xmi:Extension extender="Enterprise Architect">
                  <connectors>
                    <connector xmi:idref="R">
                      <source xmi:idref="A"><type aggregation="none"/><style value="Union=0;Owned=0;Navigable=Non-Navigable;"/></source>
                      <target xmi:idref="B"><type aggregation="none"/><style value="Union=0;Owned=0;Navigable=Navigable;"/></target>
                      <properties ea_type="Association" direction="Source -&gt; Destination"/>
                    </connector>
                    <connector xmi:idref="S">
                      <source xmi:idref="B"><type aggregation="none"/><modifiers isNavigable="false"/><style value="Owned=0;Navigable=Unspecified;"/></source>
                      <target xmi:idref="D"><type aggregation="none"/><modifiers isNavigable="false"/><style value="Owned=0;Navigable=Unspecified;"/></target>
                      <properties ea_type="Association" direction="Unspecified"/>
                    </connector>
                  </connectors>
                </xmi:Extension>
                <uml:Model>
                """;
        ModeloLeido m = leerUml2(ea);
        assertThat(m.relaciones()).hasSize(2);
        ModeloLeido.RelacionLeida realiza = m.relaciones().stream().filter(r -> "realiza".equals(r.nombre())).findFirst().orElseThrow();
        assertThat(realiza.navegableOrigen()).isFalse();
        assertThat(realiza.navegableDestino()).isTrue();
        ModeloLeido.RelacionLeida usa = m.relaciones().stream().filter(r -> "usa".equals(r.nombre())).findFirst().orElseThrow();
        // `Unspecified` es null aunque `<modifiers isNavigable="false">` diga false.
        assertThat(usa.navegableOrigen()).isNull();
        assertThat(usa.navegableDestino()).isNull();
    }

    @Test
    void el_corpus_real_de_ea_trae_navegabilidad_en_un_conector_y_los_demas_quedan_sin_especificar() {
        ModeloLeido m = CorpusEnterpriseArchitectTest.leer(CorpusEnterpriseArchitectTest.XMI21);
        assertThat(m.relaciones()).filteredOn(r -> r.navegableOrigen() != null || r.navegableDestino() != null)
                .isNotEmpty().allSatisfy(r -> assertThat(r.tipo()).isEqualTo(RelationKind.ASSOCIATION));
        assertThat(m.relaciones()).filteredOn(r -> r.tipo() == RelationKind.GENERALIZATION)
                .allSatisfy(r -> {
                    assertThat(r.navegableOrigen()).isNull();
                    assertThat(r.navegableDestino()).isNull();
                });
    }

    // ============================================================ (f) identificador externo

    @Test
    void el_id_externo_es_el_xmi_id_de_clase_atributo_metodo_y_relacion() {
        ModeloLeido m = leerUml2("""
                <packagedElement xmi:type="uml:Class" xmi:id="EAID_AAAA_1111" name="Cliente">
                  <ownedAttribute xmi:type="uml:Property" xmi:id="EAID_ATTR_2222" name="nombre"/>
                  <ownedOperation xmi:id="EAID_OPER_3333" name="pagar"/>
                </packagedElement>
                <packagedElement xmi:type="uml:Class" xmi:id="B" name="Pedido"/>
                <packagedElement xmi:type="uml:Association" xmi:id="EAID_REL_4444" name="realiza">
                  <memberEnd xmi:idref="RA"/><memberEnd xmi:idref="RB"/>
                  <ownedEnd xmi:type="uml:Property" xmi:id="RA" type="EAID_AAAA_1111" association="EAID_REL_4444"/>
                  <ownedEnd xmi:type="uml:Property" xmi:id="RB" type="B" association="EAID_REL_4444"/>
                </packagedElement>
                """);
        ModeloLeido.ClaseLeida cliente = clase(m, "Cliente");
        assertThat(cliente.idExterno()).isEqualTo("EAID_AAAA_1111");
        assertThat(cliente.atributos().get(0).idExterno()).isEqualTo("EAID_ATTR_2222");
        assertThat(cliente.metodos().get(0).idExterno()).isEqualTo("EAID_OPER_3333");
        assertThat(m.relaciones()).singleElement().satisfies(r -> assertThat(r.idExterno()).isEqualTo("EAID_REL_4444"));
        assertThat(clase(m, "Pedido").idExterno()).isEqualTo("B");
    }

    @Test
    void en_xmi_11_de_ea_sin_id_en_el_atributo_se_usa_el_ea_guid() {
        ModeloLeido m = CorpusEnterpriseArchitectTest.leer(CorpusEnterpriseArchitectTest.XMI11);
        assertThat(m.clases()).allSatisfy(c -> assertThat(c.idExterno()).as(c.nombre()).isNotBlank());
        // El export trae `ea_guid` en los atributos (con llaves, tal cual). Este corpus no lo trae en todos
        // (`cantidad` y los literales del enum quedan en null): lo que no esta no se inventa.
        assertThat(clase(m, "Persona").atributos()).extracting(ModeloLeido.AtributoLeido::idExterno)
                .containsExactly("{A0000000-0000-4000-8000-000000000101}");
    }

    @Test
    void un_id_vacio_o_de_mas_de_255_caracteres_queda_en_null() {
        ModeloLeido m = leerUml2("<packagedElement xmi:type=\"uml:Class\" xmi:id=\"" + "x".repeat(256)
                + "\" name=\"Larga\"/><packagedElement xmi:type=\"uml:Class\" xmi:id=\"" + "y".repeat(255)
                + "\" name=\"Justa\"/>");
        assertThat(clase(m, "Larga").idExterno()).isNull();
        assertThat(clase(m, "Justa").idExterno()).hasSize(255);
    }

    // ================================================================= archivos viejos

    @Test
    void un_archivo_sin_direccion_ni_navegabilidad_se_importa_con_los_valores_por_defecto() {
        ModeloLeido m = CorpusEnterpriseArchitectTest.leer(CorpusEnterpriseArchitectTest.XMI251);
        assertThat(m.clases()).isNotEmpty();
        assertThat(m.clases()).flatExtracting(ModeloLeido.ClaseLeida::metodos)
                .flatExtracting(ModeloLeido.MetodoLeido::parametros)
                .allSatisfy(p -> assertThat(p.direccion()).isEqualTo("in"));
    }
}
