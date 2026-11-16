package com.uagrm.colabmodel.interop;

import com.uagrm.colabmodel.modelcore.metamodel.UmlAttributeRepository;
import com.uagrm.colabmodel.modelcore.metamodel.UmlClassRepository;
import com.uagrm.colabmodel.modelcore.metamodel.UmlMethodRepository;
import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.tuple;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/**
 * Contrato UML 2.5.1 v1, rebanada (c), lado importacion: `isStatic` e `isReadOnly` del atributo salen del archivo
 * en sus tres formas (UML 2.x, UML 1.x y la Extension de EA) y, si el archivo no los dice, valen false.
 *
 * Ningun export real de EA del repositorio trae un atributo estatico o de solo lectura (todos dicen `static="0"` y
 * `changeability="changeable"`), asi que las formas con valor verdadero son las de la especificacion y la
 * documentacion de EA: hipotesis hasta la tanda 2b en un EA real.
 */
class LectorXmiAtributosMarcasTest {

    private static ModeloLeido leer(String xmi) {
        return new LectorXmi().leer(xmi.getBytes(StandardCharsets.UTF_8));
    }

    private static ModeloLeido.AtributoLeido atributo(ModeloLeido m, String nombre) {
        return m.clases().get(0).atributos().stream().filter(a -> a.nombre().equals(nombre)).findFirst()
                .orElseThrow(() -> new AssertionError("falta " + nombre));
    }

    private static void marcas(ModeloLeido m, String nombre, boolean estatico, boolean soloLectura) {
        assertThat(atributo(m, nombre).esEstatico()).as(nombre + ".esEstatico").isEqualTo(estatico);
        assertThat(atributo(m, nombre).soloLectura()).as(nombre + ".soloLectura").isEqualTo(soloLectura);
    }

    private static final String UML2 = """
            <?xml version="1.0" encoding="UTF-8"?>
            <xmi:XMI xmi:version="2.1" xmlns:xmi="http://schema.omg.org/spec/XMI/2.1" xmlns:uml="http://schema.omg.org/spec/UML/2.1">
              <uml:Model xmi:type="uml:Model" name="M">
                <packagedElement xmi:type="uml:Class" xmi:id="C1" name="Config">
                  <ownedAttribute xmi:type="uml:Property" xmi:id="A1" name="contador" isStatic="true"/>
                  <ownedAttribute xmi:type="uml:Property" xmi:id="A2" name="version" isReadOnly="true"/>
                  <ownedAttribute xmi:type="uml:Property" xmi:id="A3" name="maximo" isStatic="true" isReadOnly="true"/>
                  <ownedAttribute xmi:type="uml:Property" xmi:id="A4" name="nombre" isStatic="false" isReadOnly="false"/>
                  <ownedAttribute xmi:type="uml:Property" xmi:id="A5" name="sinMarcas"/>
                </packagedElement>
              </uml:Model>
            </xmi:XMI>
            """;

    @Test
    void uml2_lee_isStatic_e_isReadOnly_y_el_valor_por_defecto_es_false() {
        ModeloLeido m = leer(UML2);
        marcas(m, "contador", true, false);
        marcas(m, "version", false, true);
        marcas(m, "maximo", true, true);
        marcas(m, "nombre", false, false);
        marcas(m, "sinMarcas", false, false);
    }

    @Test
    void uml1_lee_ownerScope_classifier_y_changeability_frozen() {
        ModeloLeido m = leer("""
                <?xml version="1.0" encoding="UTF-8"?>
                <XMI xmi.version="1.1" xmlns:UML="omg.org/UML1.3">
                  <XMI.content>
                    <UML:Model name="M" xmi.id="MX">
                      <UML:Namespace.ownedElement>
                        <UML:Class name="Config" xmi.id="C1" visibility="public">
                          <UML:Classifier.feature>
                            <UML:Attribute name="contador" xmi.id="A1" visibility="public" ownerScope="classifier"/>
                            <UML:Attribute name="version" xmi.id="A2" visibility="public" ownerScope="instance" changeability="frozen"/>
                            <UML:Attribute name="nombre" xmi.id="A3" visibility="public" ownerScope="instance" changeability="changeable"/>
                          </UML:Classifier.feature>
                        </UML:Class>
                      </UML:Namespace.ownedElement>
                    </UML:Model>
                  </XMI.content>
                </XMI>
                """);
        marcas(m, "contador", true, false);
        marcas(m, "version", false, true);
        marcas(m, "nombre", false, false);
    }

    @Test
    void la_extension_de_ea_dice_static_y_changeability_en_las_properties_del_atributo() {
        String sinMarcasUml = UML2.replace(" isStatic=\"true\"", "").replace(" isReadOnly=\"true\"", "")
                .replace(" isStatic=\"false\"", "").replace(" isReadOnly=\"false\"", "");
        ModeloLeido m = leer(sinMarcasUml.replace("</uml:Model>", "</uml:Model>" + """
                <xmi:Extension extender="Enterprise Architect">
                  <elements>
                    <element xmi:idref="C1"><attributes>
                      <attribute xmi:idref="A1" name="contador"><properties derived="0" collection="false" static="1" duplicates="0" changeability="changeable"/></attribute>
                      <attribute xmi:idref="A2" name="version"><properties derived="0" collection="false" static="0" duplicates="0" changeability="frozen"/></attribute>
                      <attribute xmi:idref="A3" name="maximo"><properties derived="0" collection="false" static="1" duplicates="0" changeability="frozen"/></attribute>
                      <attribute xmi:idref="A4" name="nombre"><properties derived="0" collection="false" static="0" duplicates="0" changeability="changeable"/></attribute>
                    </attributes></element>
                  </elements>
                </xmi:Extension>
                """));
        marcas(m, "contador", true, false);
        marcas(m, "version", false, true);
        marcas(m, "maximo", true, true);
        marcas(m, "nombre", false, false);
        marcas(m, "sinMarcas", false, false);
    }

    @Test
    void un_archivo_viejo_sin_las_marcas_se_importa_igual() {
        ModeloLeido m = leer(UML2.replace(" isStatic=\"true\"", "").replace(" isReadOnly=\"true\"", ""));
        assertThat(m.clases().get(0).atributos()).extracting(ModeloLeido.AtributoLeido::nombre)
                .containsExactly("contador", "version", "maximo", "nombre", "sinMarcas");
        assertThat(m.clases().get(0).atributos()).allSatisfy(a -> {
            assertThat(a.esEstatico()).isFalse();
            assertThat(a.soloLectura()).isFalse();
        });
    }

    @Test
    void la_propuesta_lleva_las_marcas_hasta_el_atributo_que_se_agregara() {
        UUID diagrama = UUID.randomUUID();
        UmlClassRepository classes = mock(UmlClassRepository.class);
        when(classes.findByDiagramIdAndDeletedAtIsNullOrderByNameAsc(diagrama)).thenReturn(List.of());
        PropuestaDeImportacion p = new ServicioDeImportacion(List.of(new LectorXmi()), classes,
                mock(UmlAttributeRepository.class), mock(UmlMethodRepository.class))
                .proponer(diagrama, "atributos.xmi", UML2.getBytes(StandardCharsets.UTF_8));
        assertThat(p.clases().get(0).atributos())
                .extracting(PropuestaDeImportacion.AtributoPropuesto::nombre,
                        PropuestaDeImportacion.AtributoPropuesto::esEstatico,
                        PropuestaDeImportacion.AtributoPropuesto::soloLectura)
                .containsExactly(tuple("contador", true, false), tuple("version", false, true),
                        tuple("maximo", true, true), tuple("nombre", false, false), tuple("sinMarcas", false, false));
    }
}
