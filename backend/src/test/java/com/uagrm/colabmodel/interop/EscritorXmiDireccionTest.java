package com.uagrm.colabmodel.interop;

import static com.uagrm.colabmodel.interop.EscritorXmiInterfazTest.atributo;
import static com.uagrm.colabmodel.interop.EscritorXmiInterfazTest.clase;
import static com.uagrm.colabmodel.interop.EscritorXmiInterfazTest.metodo;
import static com.uagrm.colabmodel.interop.EscritorXmiInterfazTest.referenciasRotas;
import static com.uagrm.colabmodel.interop.EscritorXmiInterfazTest.relacion;
import static com.uagrm.colabmodel.interop.EscritorXmiInterfazTest.sinNovedades;
import static org.assertj.core.api.Assertions.assertThat;

import com.uagrm.colabmodel.modelcore.metamodel.RelationKind;
import com.uagrm.colabmodel.modelcore.metamodel.UmlAttribute;
import com.uagrm.colabmodel.modelcore.metamodel.UmlClass;
import com.uagrm.colabmodel.modelcore.metamodel.UmlMethod;
import com.uagrm.colabmodel.modelcore.metamodel.UmlRelationship;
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
 * Rebanadas (d), (e) y (f) en el escritor: direccion de parametros, navegabilidad e identificador externo.
 * La parte UML es estandar; lo que EA lee de su Extension para la direccion del conector esta en
 * `EscritorXmi.direccionEa` (dos valores con export real, dos hipotesis).
 */
class EscritorXmiDireccionTest {

    private static final UUID CLIENTE = UUID.fromString("b0000000-0000-4000-8000-000000000001");
    private static final UUID PEDIDO = UUID.fromString("b0000000-0000-4000-8000-000000000002");
    private static final UUID PRODUCTO = UUID.fromString("b0000000-0000-4000-8000-000000000003");
    private static final UUID FACTURA = UUID.fromString("b0000000-0000-4000-8000-000000000004");

    static final String EXT_CLASE = "EAID_AAAAAAAA_1111_4222_8333_444444444441";
    static final String EXT_ATRIBUTO = "EAID_AAAAAAAA_1111_4222_8333_444444444442";
    static final String EXT_METODO = "EAID_AAAAAAAA_1111_4222_8333_444444444443";
    static final String EXT_RELACION = "EAID_AAAAAAAA_1111_4222_8333_444444444444";

    private static UmlRelationship rel(int n, UUID o, UUID d, RelationKind k, String nombre, Boolean s, Boolean t) {
        UmlRelationship r = relacion(n, o, d, k, nombre);
        r.setSourceNavigable(s);
        r.setTargetNavigable(t);
        return r;
    }

    /** El modelo de la tanda 3: las cuatro formas de navegabilidad, tres direcciones de parametro y ids externos. */
    static EscritorXmiInterfazTest.Modelo tanda3() {
        UmlClass cliente = clase(CLIENTE, "Cliente", null, false);
        cliente.setExternalId(EXT_CLASE);
        UmlAttribute nombre = atributo(1, CLIENTE, "nombre", "string", false);
        nombre.setExternalId(EXT_ATRIBUTO);
        UmlMethod reservar = metodo(1, PEDIDO, "reservar", "boolean", "["
                + "{\"name\":\"cantidad\",\"type\":\"int\",\"direction\":\"in\"},"
                + "{\"name\":\"stock\",\"type\":\"int\",\"direction\":\"inout\"},"
                + "{\"name\":\"motivo\",\"type\":\"string\",\"direction\":\"out\"}]");
        reservar.setExternalId(EXT_METODO);
        UmlRelationship hace = rel(1, PEDIDO, CLIENTE, RelationKind.ASSOCIATION, "hace", null, null);
        UmlRelationship contiene = rel(2, PEDIDO, PRODUCTO, RelationKind.ASSOCIATION, "contiene", true, true);
        UmlRelationship factura = rel(3, FACTURA, PEDIDO, RelationKind.ASSOCIATION, "factura", false, false);
        UmlRelationship emite = rel(4, CLIENTE, FACTURA, RelationKind.ASSOCIATION, "emite", true, false);
        emite.setExternalId(EXT_RELACION);
        return new EscritorXmiInterfazTest.Modelo(
                List.of(cliente, clase(PEDIDO, "Pedido", null, false), clase(PRODUCTO, "Producto", null, false),
                        clase(FACTURA, "Factura", null, false)),
                List.of(nombre, atributo(2, PEDIDO, "fecha", "string", false)), List.of(reservar),
                List.of(hace, contiene, factura, emite));
    }

    // ================================================================ (d) direction

    @ParameterizedTest
    @EnumSource(EscritorXmi.Perfil.class)
    void el_parametro_lleva_su_direccion_y_el_retorno_sigue_siendo_return(EscritorXmi.Perfil perfil) {
        Document doc = EscritorXmiInterfazTest.parsear(tanda3().exportar(perfil).xmi());

        assertThat(por(doc, "ownedParameter", "cantidad").getAttribute("direction")).isEqualTo("in");
        assertThat(por(doc, "ownedParameter", "stock").getAttribute("direction")).isEqualTo("inout");
        assertThat(por(doc, "ownedParameter", "motivo").getAttribute("direction")).isEqualTo("out");
        assertThat(por(doc, "ownedParameter", "return").getAttribute("direction")).isEqualTo("return");
        assertThat(referenciasRotas(doc)).isEmpty();
    }

    @ParameterizedTest
    @EnumSource(EscritorXmi.Perfil.class)
    void sin_direccion_o_con_un_valor_raro_el_parametro_sale_in(EscritorXmi.Perfil perfil) {
        UmlMethod m = metodo(1, PEDIDO, "calcular", "void",
                "[{\"name\":\"a\",\"type\":\"int\"},{\"name\":\"b\",\"type\":\"int\",\"direction\":\"sideways\"}]");
        var modelo = new EscritorXmiInterfazTest.Modelo(List.of(clase(PEDIDO, "Pedido", null, false)), List.of(),
                List.of(m), List.of());
        Document doc = EscritorXmiInterfazTest.parsear(modelo.exportar(perfil).xmi());
        assertThat(por(doc, "ownedParameter", "a").getAttribute("direction")).isEqualTo("in");
        assertThat(por(doc, "ownedParameter", "b").getAttribute("direction")).isEqualTo("in");
    }

    // ============================================================ (e) navegabilidad

    @Test
    void el_perfil_ea_lista_en_navigableOwnedEnd_los_extremos_navegables() {
        Document doc = EscritorXmiInterfazTest.parsear(tanda3().exportar(EscritorXmi.Perfil.ENTERPRISE_ARCHITECT).xmi());

        // null/null = sin especificar: no se lista ningun extremo.
        assertThat(navegables(doc, "hace")).isEmpty();
        assertThat(navegables(doc, "contiene")).containsExactlyElementsOf(miembros(doc, "contiene"));
        assertThat(navegables(doc, "factura")).isEmpty();
        // En «emite» el navegable es el ORIGEN (primer memberEnd en EA).
        assertThat(navegables(doc, "emite")).containsExactly(miembros(doc, "emite").get(0));
        assertThat(referenciasRotas(doc)).isEmpty();
    }

    @Test
    void el_perfil_estandar_pone_cada_extremo_navegable_dentro_de_su_clase_y_lista_destino_y_origen() {
        Document doc = EscritorXmiInterfazTest.parsear(tanda3().exportar(EscritorXmi.Perfil.ESTANDAR).xmi());

        // Forma del export real de EA: memberEnd destino y luego origen; navigableOwnedEnd no se usa.
        for (String r : List.of("hace", "contiene", "factura", "emite")) {
            assertThat(por(doc, "packagedElement", r).hasAttribute("navigableOwnedEnd")).as(r).isFalse();
            assertThat(miembros(doc, r).get(0)).as(r).endsWith("-dst");
            assertThat(miembros(doc, r).get(1)).as(r).endsWith("-src");
        }
        // «hace» y «factura» sin navegabilidad: los dos extremos son ownedEnd de la asociacion.
        assertThat(extremosDe(por(doc, "packagedElement", "hace"), "ownedEnd")).hasSize(2);
        assertThat(extremosDe(por(doc, "packagedElement", "factura"), "ownedEnd")).hasSize(2);
        // «contiene» (true/true): ninguno es de la asociacion; Pedido tiene el extremo hacia Producto y Producto, el inverso.
        assertThat(extremosDe(por(doc, "packagedElement", "contiene"), "ownedEnd")).isEmpty();
        assertThat(extremosDe(por(doc, "packagedElement", "Pedido"), "ownedAttribute")).anyMatch(id -> id.endsWith("-dst"));
        assertThat(extremosDe(por(doc, "packagedElement", "Producto"), "ownedAttribute")).anyMatch(id -> id.endsWith("-src"));
        // «emite» (true/false): el navegable es el origen, y vive en la clase del DESTINO (Factura); el otro es de la asociacion.
        assertThat(extremosDe(por(doc, "packagedElement", "emite"), "ownedEnd")).hasSize(1).allMatch(id -> id.endsWith("-dst"));
        assertThat(extremosDe(por(doc, "packagedElement", "Factura"), "ownedAttribute")).anyMatch(id -> id.contains("-src"));
        assertThat(referenciasRotas(doc)).isEmpty();
    }

    @Test
    void el_perfil_ea_dice_la_direccion_y_la_navegabilidad_en_el_conector() {
        Document doc = EscritorXmiInterfazTest.parsear(tanda3().exportar(EscritorXmi.Perfil.ENTERPRISE_ARCHITECT).xmi());

        assertThat(conector(doc, "hace")).containsExactly("Unspecified", "false", "false");
        assertThat(estilos(doc, "hace")).containsExactly("Unspecified", "Unspecified");
        assertThat(estilos(doc, "contiene")).containsExactly("Navigable", "Navigable");
        assertThat(estilos(doc, "factura")).containsExactly("Non-Navigable", "Non-Navigable");
        assertThat(estilos(doc, "emite")).containsExactly("Navigable", "Non-Navigable");
        assertThat(conector(doc, "contiene")).containsExactly("Bi-Directional", "true", "true");
        assertThat(conector(doc, "factura")).containsExactly("Unspecified", "false", "false");
        assertThat(conector(doc, "emite")).containsExactly("Destination -> Source", "true", "false");
    }

    @Test
    void un_modelo_sin_navegabilidad_sale_como_sin_especificar() {
        // Cambio de la ronda 2 (S2): antes un `null` se escribia como «hacia el destino» (dato que el modelo no tenia).
        Document doc = EscritorXmiInterfazTest.parsear(sinNovedades().exportar(EscritorXmi.Perfil.ENTERPRISE_ARCHITECT).xmi());
        assertThat(conector(doc, "hace")).containsExactly("Unspecified", "false", "false");
    }

    // ============================================================== (f) externalId

    @ParameterizedTest
    @EnumSource(EscritorXmi.Perfil.class)
    void el_externalId_es_el_xmi_id_de_clase_atributo_metodo_y_relacion(EscritorXmi.Perfil perfil) {
        EscritorXmi.Exportado e = tanda3().exportar(perfil);
        Document doc = EscritorXmiInterfazTest.parsear(e.xmi());

        assertThat(por(doc, "packagedElement", "Cliente").getAttribute("xmi:id")).isEqualTo(EXT_CLASE);
        assertThat(por(doc, "ownedAttribute", "nombre").getAttribute("xmi:id")).isEqualTo(EXT_ATRIBUTO);
        assertThat(por(doc, "ownedOperation", "reservar").getAttribute("xmi:id")).isEqualTo(EXT_METODO);
        assertThat(por(doc, "packagedElement", "emite").getAttribute("xmi:id")).isEqualTo(EXT_RELACION);
        assertThat(referenciasRotas(doc)).isEmpty();
        assertThat(e.perdidas()).noneMatch(p -> p.contains("identificador externo"));
        // Los que no traen externalId siguen como siempre.
        assertThat(por(doc, "packagedElement", "Pedido").getAttribute("xmi:id"))
                .isEqualTo(perfil == EscritorXmi.Perfil.ENTERPRISE_ARCHITECT
                        ? "EAID_B0000000_0000_4000_8000_000000000002" : "cb0000000-0000-4000-8000-000000000002");
    }

    @Test
    void el_perfil_estandar_declara_que_ea_no_conserva_el_xmi_id_y_el_ea_no() {
        assertThat(tanda3().exportar(EscritorXmi.Perfil.ESTANDAR).perdidas())
                .anyMatch(p -> p.contains("asigna identificadores propios"));
        assertThat(tanda3().exportar(EscritorXmi.Perfil.ENTERPRISE_ARCHITECT).perdidas())
                .noneMatch(p -> p.contains("asigna identificadores propios"));
        assertThat(sinNovedades().exportar(EscritorXmi.Perfil.ESTANDAR).perdidas())
                .noneMatch(p -> p.contains("asigna identificadores propios"));
    }

    @Test
    void el_perfil_ea_usa_el_mismo_id_en_la_extension() {
        Document doc = EscritorXmiInterfazTest.parsear(tanda3().exportar(EscritorXmi.Perfil.ENTERPRISE_ARCHITECT).xmi());
        assertThat(idrefs(doc, "element")).contains(EXT_CLASE);
        assertThat(idrefs(doc, "connector")).contains(EXT_RELACION);
        assertThat(idrefs(doc, "attribute")).contains(EXT_ATRIBUTO);
    }

    @ParameterizedTest
    @EnumSource(EscritorXmi.Perfil.class)
    void un_externalId_repetido_o_invalido_cae_al_id_nuevo_y_se_declara(EscritorXmi.Perfil perfil) {
        var base = tanda3();
        base.clases().get(1).setExternalId(EXT_CLASE);              // repite el de Cliente
        base.clases().get(2).setExternalId("con espacios");          // no es un xmi:id valido
        EscritorXmi.Exportado e = base.exportar(perfil);
        Document doc = EscritorXmiInterfazTest.parsear(e.xmi());

        assertThat(por(doc, "packagedElement", "Cliente").getAttribute("xmi:id")).isEqualTo(EXT_CLASE);
        assertThat(por(doc, "packagedElement", "Pedido").getAttribute("xmi:id")).isNotEqualTo(EXT_CLASE);
        assertThat(por(doc, "packagedElement", "Producto").getAttribute("xmi:id")).doesNotContain(" ");
        assertThat(e.perdidas()).anyMatch(p -> p.startsWith("Pedido") && p.contains("lo usa otro elemento"))
                .anyMatch(p -> p.startsWith("Producto") && p.contains("no es un xmi:id valido"));
        assertThat(referenciasRotas(doc)).isEmpty();
        List<String> ids = new ArrayList<>();
        for (Element el : EscritorXmiInterfazTest.todos(doc)) {
            if (el.hasAttribute("xmi:id")) ids.add(el.getAttribute("xmi:id"));
        }
        assertThat(ids).doesNotHaveDuplicates();
    }

    @ParameterizedTest
    @EnumSource(EscritorXmi.Perfil.class)
    void exportar_dos_veces_da_el_mismo_archivo(EscritorXmi.Perfil perfil) {
        assertThat(tanda3().exportar(perfil).xmi()).isEqualTo(tanda3().exportar(perfil).xmi());
    }

    @ParameterizedTest
    @EnumSource(EscritorXmi.Perfil.class)
    void se_relee_sin_romperse(EscritorXmi.Perfil perfil) {
        var leido = new LectorXmi().leer(tanda3().exportar(perfil).xmi());
        assertThat(leido.clases()).hasSize(4);
        assertThat(leido.relaciones()).hasSize(4);
    }

    /** No prueba nada: con `-Dejemplos.escribir=<carpeta>` escribe los archivos de la tanda 3. */
    @ParameterizedTest
    @EnumSource(EscritorXmi.Perfil.class)
    void escribe_los_ejemplos_para_abrir_en_ea(EscritorXmi.Perfil perfil) throws IOException {
        String carpeta = System.getProperty("ejemplos.escribir");
        org.junit.jupiter.api.Assumptions.assumeTrue(carpeta != null, "solo con -Dejemplos.escribir=<carpeta>");
        Files.createDirectories(Path.of(carpeta));
        String nombre = perfil == EscritorXmi.Perfil.ENTERPRISE_ARCHITECT
                ? "direccion-navegabilidad-identificador-ea.xml" : "direccion-navegabilidad-identificador-estandar.xmi";
        Files.write(Path.of(carpeta, nombre), tanda3().exportar(perfil).xmi());
    }

    // ================================================================= AYUDAS

    private static Element por(Document doc, String etiqueta, String nombre) {
        NodeList nodos = doc.getElementsByTagName(etiqueta);
        for (int i = 0; i < nodos.getLength(); i++) {
            Element e = (Element) nodos.item(i);
            if (nombre.equals(e.getAttribute("name"))) return e;
        }
        throw new AssertionError("no hay " + etiqueta + " " + nombre);
    }

    private static List<String> idrefs(Document doc, String etiqueta) {
        List<String> r = new ArrayList<>();
        NodeList nodos = doc.getElementsByTagName(etiqueta);
        for (int i = 0; i < nodos.getLength(); i++) r.add(((Element) nodos.item(i)).getAttribute("xmi:idref"));
        return r;
    }

    /** El valor de `Navigable=` del estilo de cada extremo (origen, destino) del conector. */
    private static List<String> estilos(Document doc, String nombre) {
        Element c = por(doc, "connector", nombre);
        List<String> r = new ArrayList<>();
        for (String lado : List.of("source", "target")) {
            Element e = (Element) c.getElementsByTagName(lado).item(0);
            String v = ((Element) e.getElementsByTagName("style").item(0)).getAttribute("value");
            r.add(v.replaceAll(".*Navigable=([A-Za-z-]+);.*", "$1"));
        }
        return r;
    }

    /** Los ids de los hijos directos con esa etiqueta. */
    private static List<String> extremosDe(Element padre, String etiqueta) {
        List<String> r = new ArrayList<>();
        for (Element h : EscritorXmiInterfazTest.hijos(padre, etiqueta)) r.add(h.getAttribute("xmi:id"));
        return r;
    }

    private static List<String> navegables(Document doc, String relacion) {
        String v = por(doc, "packagedElement", relacion).getAttribute("navigableOwnedEnd");
        return v.isBlank() ? List.of() : List.of(v.split(" "));
    }

    private static List<String> miembros(Document doc, String relacion) {
        return List.of(por(doc, "packagedElement", relacion).getAttribute("memberEnd").split(" "));
    }

    /** {direction, isNavigable del origen, isNavigable del destino} del conector de la asociacion con ese nombre. */
    private static List<String> conector(Document doc, String nombre) {
        Element c = por(doc, "connector", nombre);
        String direccion = ((Element) c.getElementsByTagName("properties").item(0)).getAttribute("direction");
        String origen = ((Element) ((Element) c.getElementsByTagName("source").item(0))
                .getElementsByTagName("modifiers").item(0)).getAttribute("isNavigable");
        String destino = ((Element) ((Element) c.getElementsByTagName("target").item(0))
                .getElementsByTagName("modifiers").item(0)).getAttribute("isNavigable");
        return List.of(direccion, origen, destino);
    }
}
