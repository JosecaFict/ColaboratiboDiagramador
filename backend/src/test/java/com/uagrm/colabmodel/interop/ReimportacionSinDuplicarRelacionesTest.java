package com.uagrm.colabmodel.interop;

import com.uagrm.colabmodel.modelcore.metamodel.RelationKind;
import com.uagrm.colabmodel.modelcore.metamodel.UmlAttributeRepository;
import com.uagrm.colabmodel.modelcore.metamodel.UmlClass;
import com.uagrm.colabmodel.modelcore.metamodel.UmlClassRepository;
import com.uagrm.colabmodel.modelcore.metamodel.UmlMethodRepository;
import com.uagrm.colabmodel.modelcore.metamodel.UmlRelationship;
import com.uagrm.colabmodel.modelcore.metamodel.UmlRelationshipRepository;
import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/** H1 de Pepe (E02.3): reimportar el mismo archivo no duplica las relaciones que ya estan en el diagrama. */
class ReimportacionSinDuplicarRelacionesTest {

    private static final String XMI = """
            <?xml version="1.0" encoding="UTF-8"?>
            <xmi:XMI xmi:version="2.1" xmlns:xmi="http://schema.omg.org/spec/XMI/2.1" xmlns:uml="http://schema.omg.org/spec/UML/2.1">
              <uml:Model xmi:type="uml:Model" name="M">
                <packagedElement xmi:type="uml:Class" xmi:id="C1" name="Cliente"/>
                <packagedElement xmi:type="uml:Class" xmi:id="C2" name="Pedido"/>
                <packagedElement xmi:type="uml:Class" xmi:id="C3" name="Producto"/>
                <packagedElement xmi:type="uml:Association" xmi:id="R1" name="realiza">
                  <ownedEnd xmi:type="uml:Property" xmi:id="R1a" type="C1" association="R1"/>
                  <memberEnd xmi:idref="R1a"/>
                  <ownedEnd xmi:type="uml:Property" xmi:id="R1b" type="C2" association="R1"/>
                  <memberEnd xmi:idref="R1b"/>
                </packagedElement>
                <packagedElement xmi:type="uml:Association" xmi:id="R2" name="contiene">
                  <ownedEnd xmi:type="uml:Property" xmi:id="R2a" type="C2" association="R2"/>
                  <memberEnd xmi:idref="R2a"/>
                  <ownedEnd xmi:type="uml:Property" xmi:id="R2b" type="C3" association="R2"/>
                  <memberEnd xmi:idref="R2b"/>
                </packagedElement>
              </uml:Model>
            </xmi:XMI>
            """;

    private final UUID diagrama = UUID.randomUUID();

    private static UmlClass clase(UUID diagrama, String nombre) {
        UmlClass c = new UmlClass();
        c.setId(UUID.randomUUID());
        c.setDiagramId(diagrama);
        c.setName(nombre);
        return c;
    }

    private static UmlRelationship relacion(UUID diagrama, UmlClass o, UmlClass d, RelationKind k, String nombre) {
        UmlRelationship r = new UmlRelationship();
        r.setId(UUID.randomUUID());
        r.setDiagramId(diagrama);
        r.setSourceClassId(o.getId());
        r.setTargetClassId(d.getId());
        r.setKind(k);
        r.setName(nombre);
        return r;
    }

    private PropuestaDeImportacion proponer(List<UmlClass> clases, List<UmlRelationship> existentes) {
        UmlClassRepository classes = mock(UmlClassRepository.class);
        when(classes.findByDiagramIdAndDeletedAtIsNullOrderByNameAsc(diagrama)).thenReturn(clases);
        UmlRelationshipRepository rels = mock(UmlRelationshipRepository.class);
        when(rels.findByDiagramIdAndDeletedAtIsNull(diagrama)).thenReturn(existentes);
        return new ServicioDeImportacion(List.of(new LectorXmi()), classes, mock(UmlAttributeRepository.class),
                mock(UmlMethodRepository.class), rels).proponer(diagrama, "m.xmi", XMI.getBytes(StandardCharsets.UTF_8));
    }

    @Test
    void la_primera_importacion_propone_todas_las_relaciones() {
        PropuestaDeImportacion p = proponer(List.of(), List.of());
        assertThat(p.relaciones()).hasSize(2);
        assertThat(p.advertencias()).noneMatch(a -> a.contains("relacion"));
    }

    @Test
    void importar_dos_veces_el_mismo_archivo_no_propone_ninguna_relacion_ni_duplica() {
        UmlClass cliente = clase(diagrama, "Cliente");
        UmlClass pedido = clase(diagrama, "Pedido");
        UmlClass producto = clase(diagrama, "Producto");
        // El diagrama ya tiene lo que dejo la primera importacion (nombres con otras mayusculas, a proposito).
        PropuestaDeImportacion p = proponer(List.of(cliente, pedido, producto),
                List.of(relacion(diagrama, cliente, pedido, RelationKind.ASSOCIATION, "REALIZA"),
                        relacion(diagrama, pedido, producto, RelationKind.ASSOCIATION, "Contiene")));
        assertThat(p.relaciones()).isEmpty();
        assertThat(p.advertencias()).anyMatch(a -> a.contains("2 relaciones ya existen")
                && a.contains("no se crean de nuevo"));
    }

    @Test
    void una_relacion_nueva_entre_clases_existentes_si_entra() {
        UmlClass cliente = clase(diagrama, "Cliente");
        UmlClass pedido = clase(diagrama, "Pedido");
        UmlClass producto = clase(diagrama, "Producto");
        PropuestaDeImportacion p = proponer(List.of(cliente, pedido, producto),
                List.of(relacion(diagrama, cliente, pedido, RelationKind.ASSOCIATION, "realiza")));
        assertThat(p.relaciones()).singleElement().satisfies(r -> assertThat(r.nombre()).isEqualTo("contiene"));
        assertThat(p.advertencias()).anyMatch(a -> a.contains("1 relacion ya existe"));
    }

    @Test
    void otro_tipo_u_otro_nombre_entre_las_mismas_clases_no_cuenta_como_existente() {
        UmlClass cliente = clase(diagrama, "Cliente");
        UmlClass pedido = clase(diagrama, "Pedido");
        UmlClass producto = clase(diagrama, "Producto");
        PropuestaDeImportacion p = proponer(List.of(cliente, pedido, producto),
                List.of(relacion(diagrama, cliente, pedido, RelationKind.AGGREGATION, "realiza"),
                        relacion(diagrama, pedido, producto, RelationKind.ASSOCIATION, "otro")));
        assertThat(p.relaciones()).hasSize(2);
    }

    @Test
    void si_una_de_las_clases_es_nueva_la_relacion_entra_aunque_haya_otra_parecida() {
        UmlClass cliente = clase(diagrama, "Cliente");
        UmlClass pedido = clase(diagrama, "Pedido");
        PropuestaDeImportacion p = proponer(List.of(cliente, pedido),
                List.of(relacion(diagrama, cliente, pedido, RelationKind.ASSOCIATION, "realiza")));
        assertThat(p.relaciones()).singleElement().satisfies(r -> assertThat(r.nombre()).isEqualTo("contiene"));
    }

    @Test
    void dos_asociaciones_entre_las_mismas_clases_que_solo_difieren_en_el_rol_no_se_pierden() {
        String vuelos = """
                <?xml version="1.0" encoding="UTF-8"?>
                <xmi:XMI xmi:version="2.1" xmlns:xmi="http://schema.omg.org/spec/XMI/2.1" xmlns:uml="http://schema.omg.org/spec/UML/2.1">
                  <uml:Model xmi:type="uml:Model" name="M">
                    <packagedElement xmi:type="uml:Class" xmi:id="V" name="Vuelo"/>
                    <packagedElement xmi:type="uml:Class" xmi:id="P" name="Aeropuerto"/>
                    <packagedElement xmi:type="uml:Association" xmi:id="R1">
                      <memberEnd xmi:idref="R1a"/><memberEnd xmi:idref="R1b"/>
                      <ownedEnd xmi:type="uml:Property" xmi:id="R1a" type="V" association="R1"/>
                      <ownedEnd xmi:type="uml:Property" xmi:id="R1b" name="origen" type="P" association="R1"/>
                    </packagedElement>
                    <packagedElement xmi:type="uml:Association" xmi:id="R2">
                      <memberEnd xmi:idref="R2a"/><memberEnd xmi:idref="R2b"/>
                      <ownedEnd xmi:type="uml:Property" xmi:id="R2a" type="V" association="R2"/>
                      <ownedEnd xmi:type="uml:Property" xmi:id="R2b" name="destino" type="P" association="R2"/>
                    </packagedElement>
                  </uml:Model>
                </xmi:XMI>
                """;
        UmlClass vuelo = clase(diagrama, "Vuelo");
        UmlClass aeropuerto = clase(diagrama, "Aeropuerto");
        UmlRelationship yaEsta = relacion(diagrama, vuelo, aeropuerto, RelationKind.ASSOCIATION, null);
        yaEsta.setTargetRole("origen");
        UmlClassRepository classes = mock(UmlClassRepository.class);
        when(classes.findByDiagramIdAndDeletedAtIsNullOrderByNameAsc(diagrama)).thenReturn(List.of(vuelo, aeropuerto));
        UmlRelationshipRepository rels = mock(UmlRelationshipRepository.class);
        when(rels.findByDiagramIdAndDeletedAtIsNull(diagrama)).thenReturn(List.of(yaEsta));
        PropuestaDeImportacion p = new ServicioDeImportacion(List.of(new LectorXmi()), classes,
                mock(UmlAttributeRepository.class), mock(UmlMethodRepository.class), rels)
                .proponer(diagrama, "vuelos.xmi", vuelos.getBytes(StandardCharsets.UTF_8));
        // La de rol `origen` ya esta; la de rol `destino` es otra y entra.
        assertThat(p.relaciones()).singleElement().satisfies(r -> {
            assertThat(r.rolDestino()).isEqualTo("destino");
        });
        assertThat(p.advertencias()).anyMatch(a -> a.contains("1 relacion ya existe"));
    }
}
