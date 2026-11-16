package com.uagrm.colabmodel.modelcore.metamodel;

import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

/**
 * V15 contra PostgreSQL REAL con datos previos: se migra una base nueva hasta V14, se inserta un modelo como lo
 * dejaba la version anterior, y se migra a V15. Las filas viejas tienen que quedar intactas, con navegabilidad y
 * `external_id` en NULL; y las columnas nuevas tienen que aceptar valores.
 *
 * Usa su propia base descartable `colabmodel_v15_test` en el mismo servidor que PostgresDePruebas
 * (`-Dcolabmodel.test.db=jdbc:postgresql://host:puerto/`). Sin PostgreSQL alcanzable se OMITE; nunca toca la de trabajo.
 */
class MigracionV15PostgresTest {

    private static final String SERVIDOR = System.getProperty("colabmodel.test.db", "jdbc:postgresql://localhost:5433/");
    private static final String USUARIO = System.getProperty("colabmodel.test.db.user", "colabmodel");
    private static final String CLAVE = System.getProperty("colabmodel.test.db.password", "colabmodel");
    private static final String BASE = "colabmodel_v15_test";

    private static boolean lista;

    @BeforeEach
    void crearLaBase() {
        try (Connection c = DriverManager.getConnection(SERVIDOR + "postgres", USUARIO, CLAVE);
             Statement s = c.createStatement()) {
            s.execute("DROP DATABASE IF EXISTS " + BASE);
            s.execute("CREATE DATABASE " + BASE);
            lista = true;
        } catch (SQLException e) {
            lista = false;
        }
        assumeTrue(lista, "No hay un PostgreSQL en " + SERVIDOR + ": se omite la prueba de V15 contra base real");
    }

    @AfterAll
    static void borrarLaBase() {
        if (!lista) return;
        try (Connection c = DriverManager.getConnection(SERVIDOR + "postgres", USUARIO, CLAVE);
             Statement s = c.createStatement()) {
            s.execute("DROP DATABASE IF EXISTS " + BASE);
        } catch (SQLException ignorada) {
            // base descartable: si no se borra ahora, la proxima corrida la recrea
        }
    }

    private static Flyway flyway(String objetivo) {
        return Flyway.configure().dataSource(SERVIDOR + BASE, USUARIO, CLAVE).target(objetivo).load();
    }

    private static String uno(Statement s, String sql) throws SQLException {
        try (ResultSet r = s.executeQuery(sql)) {
            r.next();
            return r.getString(1);
        }
    }

    @Test
    void v15_abre_sobre_un_modelo_anterior_y_deja_los_campos_nuevos_en_null() throws SQLException {
        flyway("14").migrate();
        try (Connection c = DriverManager.getConnection(SERVIDOR + BASE, USUARIO, CLAVE); Statement s = c.createStatement()) {
            s.execute("INSERT INTO users(id,email,password_hash,full_name) VALUES"
                    + " ('00000000-0000-4000-8000-000000000001','v15@test','x','V15')");
            s.execute("INSERT INTO projects(id,name,owner_id) VALUES"
                    + " ('00000000-0000-4000-8000-000000000002','P','00000000-0000-4000-8000-000000000001')");
            s.execute("INSERT INTO diagrams(id,project_id,name) VALUES"
                    + " ('00000000-0000-4000-8000-000000000003','00000000-0000-4000-8000-000000000002','D')");
            s.execute("INSERT INTO uml_class(id,diagram_id,name) VALUES"
                    + " ('00000000-0000-4000-8000-0000000000a1','00000000-0000-4000-8000-000000000003','Libro'),"
                    + " ('00000000-0000-4000-8000-0000000000a2','00000000-0000-4000-8000-000000000003','Autor')");
            s.execute("INSERT INTO uml_attribute(id,class_id,name) VALUES"
                    + " ('00000000-0000-4000-8000-0000000000b1','00000000-0000-4000-8000-0000000000a1','titulo')");
            s.execute("INSERT INTO uml_method(id,class_id,name,params) VALUES"
                    + " ('00000000-0000-4000-8000-0000000000c1','00000000-0000-4000-8000-0000000000a1','buscar',"
                    + " '[{\"name\":\"isbn\",\"type\":\"string\"}]'::jsonb)");
            s.execute("INSERT INTO uml_relationship(id,diagram_id,source_class_id,target_class_id,kind) VALUES"
                    + " ('00000000-0000-4000-8000-0000000000d1','00000000-0000-4000-8000-000000000003',"
                    + " '00000000-0000-4000-8000-0000000000a2','00000000-0000-4000-8000-0000000000a1','ASSOCIATION')");
        }

        flyway("15").migrate();

        try (Connection c = DriverManager.getConnection(SERVIDOR + BASE, USUARIO, CLAVE); Statement s = c.createStatement()) {
            // lo viejo sigue ahi, intacto
            assertThat(uno(s, "SELECT name FROM uml_class WHERE id='00000000-0000-4000-8000-0000000000a1'")).isEqualTo("Libro");
            assertThat(uno(s, "SELECT params::text FROM uml_method")).contains("isbn").doesNotContain("direction");
            // y lo nuevo vale null
            assertThat(uno(s, "SELECT source_navigable IS NULL AND target_navigable IS NULL AND external_id IS NULL"
                    + " FROM uml_relationship")).isEqualTo("t");
            assertThat(uno(s, "SELECT count(*) FROM uml_class WHERE external_id IS NULL")).isEqualTo("2");
            assertThat(uno(s, "SELECT external_id IS NULL FROM uml_attribute")).isEqualTo("t");
            assertThat(uno(s, "SELECT external_id IS NULL FROM uml_method")).isEqualTo("t");

            // las columnas nuevas aceptan valores, y navegabilidad admite true, false y null
            s.execute("UPDATE uml_relationship SET source_navigable=false, target_navigable=true, external_id='EAID_1'");
            assertThat(uno(s, "SELECT source_navigable::text || target_navigable::text || external_id FROM uml_relationship"))
                    .isEqualTo("falsetrueEAID_1");
            s.execute("UPDATE uml_class SET external_id='" + "x".repeat(255) + "' WHERE name='Libro'");
            assertThat(uno(s, "SELECT length(external_id) FROM uml_class WHERE name='Libro'")).isEqualTo("255");
        }
    }

    @Test
    void las_seis_columnas_nuevas_existen() throws SQLException {
        flyway("15").migrate();
        try (Connection c = DriverManager.getConnection(SERVIDOR + BASE, USUARIO, CLAVE); Statement s = c.createStatement()) {
            assertThat(uno(s, "SELECT count(*) FROM information_schema.columns WHERE table_schema='public' AND"
                    + " ((table_name='uml_relationship' AND column_name IN ('source_navigable','target_navigable','external_id'))"
                    + " OR (table_name IN ('uml_class','uml_attribute','uml_method') AND column_name='external_id'))"))
                    .isEqualTo("6");
        }
    }
}
