package com.uagrm.colabmodel.interop;

import static com.uagrm.colabmodel.interop.EscritorXmiInterfazTest.atributo;
import static com.uagrm.colabmodel.interop.EscritorXmiInterfazTest.clase;
import static com.uagrm.colabmodel.interop.EscritorXmiInterfazTest.referenciasRotas;
import static com.uagrm.colabmodel.interop.EscritorXmiInterfazTest.sinNovedades;
import static org.assertj.core.api.Assertions.assertThat;

import com.uagrm.colabmodel.modelcore.metamodel.UmlAttribute;
import com.uagrm.colabmodel.modelcore.metamodel.UmlClass;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.w3c.dom.Document;
import org.w3c.dom.Element;
import org.w3c.dom.NodeList;

/**
 * Rebanada (c) en el escritor: atributos estaticos y de solo lectura. En la parte UML van como `isStatic` /
 * `isReadOnly` de la `ownedAttribute` (los dos perfiles, solo cuando son true); el perfil EA los repite en
 * `<attribute><properties static changeability>` de la Extension. Esa parte es HIPOTESIS hasta la tanda 2b.
 */
class EscritorXmiAtributosTest {

    private static final UUID PRODUCTO = UUID.fromString("b0000000-0000-4000-8000-000000000001");

    /** Un modelo con los cuatro casos: estatico, solo lectura, las dos marcas y ninguna. */
    private static EscritorXmiInterfazTest.Modelo conMarcas() {
        List<UmlClass> clases = List.of(clase(PRODUCTO, "Producto", null, false));
        UmlAttribute contador = atributo(1, PRODUCTO, "contador", "int", false);
        contador.setStatic(true);
        UmlAttribute codigo = atributo(2, PRODUCTO, "codigo", "string", false);
        codigo.setReadOnly(true);
        UmlAttribute iva = atributo(3, PRODUCTO, "iva", "decimal", false);
        iva.setStatic(true);
        iva.setReadOnly(true);
        UmlAttribute nombre = atributo(4, PRODUCTO, "nombre", "string", false);
        return new EscritorXmiInterfazTest.Modelo(clases, List.of(contador, codigo, iva, nombre), List.of(), List.of());
    }

    @ParameterizedTest
    @EnumSource(EscritorXmi.Perfil.class)
    void el_atributo_lleva_estatico_y_solo_lectura_solo_cuando_son_verdaderos(EscritorXmi.Perfil perfil) {
        Document doc = EscritorXmiInterfazTest.parsear(conMarcas().exportar(perfil).xmi());

        Element contador = elemento(doc, "ownedAttribute", "contador");
        assertThat(contador.getAttribute("isStatic")).isEqualTo("true");
        assertThat(contador.hasAttribute("isReadOnly")).isFalse();
        Element codigo = elemento(doc, "ownedAttribute", "codigo");
        assertThat(codigo.getAttribute("isReadOnly")).isEqualTo("true");
        assertThat(codigo.hasAttribute("isStatic")).isFalse();
        Element iva = elemento(doc, "ownedAttribute", "iva");
        assertThat(iva.getAttribute("isStatic")).isEqualTo("true");
        assertThat(iva.getAttribute("isReadOnly")).isEqualTo("true");
        Element nombre = elemento(doc, "ownedAttribute", "nombre");
        assertThat(nombre.hasAttribute("isStatic")).isFalse();
        assertThat(nombre.hasAttribute("isReadOnly")).isFalse();
        assertThat(referenciasRotas(doc)).isEmpty();
    }

    @Test
    void el_perfil_ea_repite_las_marcas_en_la_extension() {
        Document doc = EscritorXmiInterfazTest.parsear(conMarcas().exportar(EscritorXmi.Perfil.ENTERPRISE_ARCHITECT).xmi());

        assertThat(propiedades(doc, "contador")).containsExactly("1", "changeable");
        assertThat(propiedades(doc, "codigo")).containsExactly("0", "frozen");
        assertThat(propiedades(doc, "iva")).containsExactly("1", "frozen");
        assertThat(propiedades(doc, "nombre")).containsExactly("0", "changeable");
    }

    @Test
    void el_perfil_estandar_no_escribe_la_extension_de_atributos() {
        Document doc = EscritorXmiInterfazTest.parsear(conMarcas().exportar(EscritorXmi.Perfil.ESTANDAR).xmi());
        assertThat(doc.getElementsByTagName("attribute").getLength()).isZero();
    }

    @ParameterizedTest
    @EnumSource(EscritorXmi.Perfil.class)
    void un_modelo_sin_marcas_no_escribe_isStatic_ni_isReadOnly_en_los_atributos(EscritorXmi.Perfil perfil) {
        Document doc = EscritorXmiInterfazTest.parsear(sinNovedades().exportar(perfil).xmi());
        NodeList nodos = doc.getElementsByTagName("ownedAttribute");
        assertThat(nodos.getLength()).isPositive();
        for (int i = 0; i < nodos.getLength(); i++) {
            Element e = (Element) nodos.item(i);
            assertThat(e.hasAttribute("isStatic")).isFalse();
            assertThat(e.hasAttribute("isReadOnly")).isFalse();
        }
    }

    @ParameterizedTest
    @EnumSource(EscritorXmi.Perfil.class)
    void se_relee_sin_romperse(EscritorXmi.Perfil perfil) {
        // Rodolfo aun no lee las marcas del atributo (rebanada c del lector): solo se comprueba que el archivo
        // sigue leyendose y conserva los cuatro atributos.
        var leido = new LectorXmi().leer(conMarcas().exportar(perfil).xmi());
        assertThat(leido.clases()).hasSize(1);
        assertThat(leido.clases().get(0).atributos()).hasSize(4);
    }

    /** No prueba nada: con `-Dejemplos.escribir=<carpeta>` escribe los archivos de la tanda 2b. */
    @ParameterizedTest
    @EnumSource(EscritorXmi.Perfil.class)
    void escribe_los_ejemplos_para_abrir_en_ea(EscritorXmi.Perfil perfil) throws IOException {
        String carpeta = System.getProperty("ejemplos.escribir");
        org.junit.jupiter.api.Assumptions.assumeTrue(carpeta != null, "solo con -Dejemplos.escribir=<carpeta>");
        Files.createDirectories(Path.of(carpeta));
        String nombre = perfil == EscritorXmi.Perfil.ENTERPRISE_ARCHITECT
                ? "atributos-estatico-solo-lectura-ea.xml" : "atributos-estatico-solo-lectura-estandar.xmi";
        Files.write(Path.of(carpeta, nombre), conMarcas().exportar(perfil).xmi());
    }

    private static Element elemento(Document doc, String etiqueta, String nombre) {
        List<Element> encontradas = new ArrayList<>();
        NodeList nodos = doc.getElementsByTagName(etiqueta);
        for (int i = 0; i < nodos.getLength(); i++) {
            Element e = (Element) nodos.item(i);
            if (nombre.equals(e.getAttribute("name"))) encontradas.add(e);
        }
        assertThat(encontradas).as(etiqueta + " " + nombre).hasSize(1);
        return encontradas.get(0);
    }

    private static List<String> propiedades(Document doc, String nombre) {
        Element p = (Element) elemento(doc, "attribute", nombre).getElementsByTagName("properties").item(0);
        return List.of(p.getAttribute("static"), p.getAttribute("changeability"));
    }
}
