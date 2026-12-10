
package com.estadisticas.db;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;

import static org.junit.jupiter.api.Assertions.*;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class DbMigracionTest {

    @TempDir
    Path carpetaTemporal;

    @Test
    void debeGenerarUuidParaLasTablasPrincipales() throws Exception {
        Path archivo = carpetaTemporal.resolve("migracion.db");

        Db.iniciar(archivo);

        try (Connection c = Db.abrir();
             Statement s = c.createStatement();
             ResultSet rs = s.executeQuery("PRAGMA table_info(empresa)")) {

            boolean existeUuid = false;

            while (rs.next()) {
                if ("uuid".equals(rs.getString("name"))) {
                    existeUuid = true;
                    break;
                }
            }

            assertTrue(existeUuid);
        }
    }

    @Test
    void debeMantenerUuidAlReiniciarLaBase() throws Exception {
        Path archivo = carpetaTemporal.resolve("persistencia.db");

        Db.iniciar(archivo);

        String uuidInicial;

        try (Connection c = Db.abrir();
             Statement s = c.createStatement()) {

            s.executeUpdate(
                "INSERT INTO empresa (nombre) VALUES ('Empresa de prueba')"
            );

            try (ResultSet rs = s.executeQuery(
                "SELECT uuid FROM empresa WHERE nombre = 'Empresa de prueba'"
            )) {
                assertTrue(rs.next());
                uuidInicial = rs.getString("uuid");
            }
        }

        Db.iniciar(archivo);

        try (Connection c = Db.abrir();
             Statement s = c.createStatement();
             ResultSet rs = s.executeQuery(
                "SELECT uuid FROM empresa WHERE nombre = 'Empresa de prueba'"
             )) {

            assertTrue(rs.next());
            assertEquals(uuidInicial, rs.getString("uuid"));
        }
    }


@Test
void debeMigrarUnaBaseExistenteSinPerderSusDatos() throws Exception {
    Path archivo = carpetaTemporal.resolve("base_antigua.db");

    // Simula una base creada con el esquema anterior.
    try (Connection c = java.sql.DriverManager.getConnection(
            "jdbc:sqlite:" + archivo.toAbsolutePath());
         Statement s = c.createStatement()) {

        s.execute("""
            CREATE TABLE empresa (
        id_empresa INTEGER PRIMARY KEY AUTOINCREMENT,
        nombre TEXT NOT NULL,
        identificacion TEXT,
        moneda TEXT NOT NULL DEFAULT 'ARS',
        zona_horaria TEXT NOT NULL DEFAULT 'America/Argentina/Buenos_Aires',
        creada_en TEXT NOT NULL DEFAULT '2026-01-01',
        activa INTEGER NOT NULL DEFAULT 1
        )
        """);

        s.execute("""
            INSERT INTO empresa (id_empresa, nombre)
            VALUES (10, 'Empresa antigua')
        """);
    }

    // Inicializa y aplica la migración.
    Db.iniciar(archivo);

    try (Connection c = Db.abrir();
         Statement s = c.createStatement();
         ResultSet rs = s.executeQuery(
             "SELECT id_empresa, nombre, uuid FROM empresa WHERE id_empresa = 10"
         )) {

        assertTrue(rs.next());
        assertEquals(10, rs.getLong("id_empresa"));
        assertEquals("Empresa antigua", rs.getString("nombre"));
        assertNotNull(rs.getString("uuid"));
        assertFalse(rs.getString("uuid").isBlank());
    }
}


@Test
void debeAgregarUuidATodasLasTablasPrincipales() throws Exception {
    Path archivo = carpetaTemporal.resolve("todas_las_tablas.db");

    Db.iniciar(archivo);

    String[] tablas = {
        "empresa",
        "usuario",
        "conjunto_datos",
        "campo_datos",
        "registro_datos",
        "importacion",
        "indicador",
        "analisis_guardado",
        "dashboard",
        "informe",
        "auditoria"
    };

    try (Connection c = Db.abrir();
         Statement s = c.createStatement()) {

        for (String tabla : tablas) {
            boolean existeUuid = false;

            try (ResultSet rs = s.executeQuery(
                "PRAGMA table_info(" + tabla + ")"
            )) {
                while (rs.next()) {
                    if ("uuid".equals(rs.getString("name"))) {
                        existeUuid = true;
                        break;
                    }
                }
            }

            assertTrue(
                existeUuid,
                "La tabla " + tabla + " no tiene columna UUID"
            );
        }
    }
}


@Test
void debeRechazarUuidDuplicados() throws Exception {
    Path archivo = carpetaTemporal.resolve("uuid_duplicados.db");

    Db.iniciar(archivo);

    String uuid = java.util.UUID.randomUUID().toString();

    try (Connection c = Db.abrir();
         Statement s = c.createStatement()) {

        try (java.sql.PreparedStatement ps = c.prepareStatement(
            "INSERT INTO empresa (nombre, uuid) VALUES (?, ?)"
        )) {
            ps.setString(1, "Empresa uno");
            ps.setString(2, uuid);
            ps.executeUpdate();
        }

        assertThrows(java.sql.SQLException.class, () -> {
            try (java.sql.PreparedStatement ps = c.prepareStatement(
                "INSERT INTO empresa (nombre, uuid) VALUES (?, ?)"
            )) {
                ps.setString(1, "Empresa dos");
                ps.setString(2, uuid);
                ps.executeUpdate();
            }
        });
    }
}


@Test
void debeGenerarUuidAutomaticamenteParaUsuario() throws Exception {
    Path archivo = carpetaTemporal.resolve("usuario_uuid.db");

    Db.iniciar(archivo);

    try (Connection c = Db.abrir();
         Statement s = c.createStatement()) {

        s.executeUpdate("""
            INSERT INTO empresa (nombre)
            VALUES ('Empresa UUID')
        """);

        s.executeUpdate("""
            INSERT INTO usuario (
                id_empresa, email, nombre, hash_contrasena, rol
            )
            VALUES (
                1, 'admin@test.com', 'Administrador', 'hash_prueba',
                'ADMINISTRADOR'
            )
        """);

        try (ResultSet rs = s.executeQuery(
            "SELECT uuid FROM usuario WHERE email = 'admin@test.com'"
        )) {
            assertTrue(rs.next());
            assertNotNull(rs.getString("uuid"));
            assertFalse(rs.getString("uuid").isBlank());
        }
    }
}



@Test
void debeGenerarUuidEnConjuntosCamposYRegistros() throws Exception {
    Path archivo = carpetaTemporal.resolve("entidades_uuid.db");

    Db.iniciar(archivo);

    try (Connection c = Db.abrir();
         Statement s = c.createStatement()) {

        s.executeUpdate("""
            INSERT INTO empresa (nombre)
            VALUES ('Empresa UUID')
        """);

        s.executeUpdate("""
            INSERT INTO usuario (
                id_empresa, email, nombre, hash_contrasena, rol
            )
            VALUES (
                1, 'admin@test.com', 'Administrador',
                'hash_prueba', 'ADMINISTRADOR'
            )
        """);

        s.executeUpdate("""
            INSERT INTO conjunto_datos (
                id_empresa, nombre, creado_por
            )
            VALUES (1, 'Ventas', 1)
        """);

        s.executeUpdate("""
            INSERT INTO campo_datos (
                id_conjunto, nombre, clave, tipo_dato, posicion
            )
            VALUES (1, 'Producto', 'producto', 'TEXTO', 1)
        """);

        s.executeUpdate("""
            INSERT INTO registro_datos (
                id_conjunto, id_empresa, creado_por
            )
            VALUES (1, 1, 1)
        """);

        String[] tablas = {
            "conjunto_datos",
            "campo_datos",
            "registro_datos"
        };

        String[] columnas = {
            "id_conjunto",
            "id_campo",
            "id_registro"
        };

        for (int i = 0; i < tablas.length; i++) {
            try (ResultSet rs = s.executeQuery(
                "SELECT uuid FROM " + tablas[i]
            )) {
                assertTrue(rs.next(), "No existe registro en " + tablas[i]);

                String uuid = rs.getString("uuid");

                assertNotNull(uuid, "UUID nulo en " + tablas[i]);
                assertFalse(uuid.isBlank(), "UUID vacío en " + tablas[i]);
            }
        }
    }
}


@Test
void debeConservarLaRelacionEntreRegistroCampoYValor() throws Exception {
    Path archivo = carpetaTemporal.resolve("valores_uuid.db");

    Db.iniciar(archivo);

    try (Connection c = Db.abrir();
         Statement s = c.createStatement()) {

        s.executeUpdate("""
            INSERT INTO empresa (nombre)
            VALUES ('Empresa UUID')
        """);

        s.executeUpdate("""
            INSERT INTO usuario (
                id_empresa, email, nombre, hash_contrasena, rol
            )
            VALUES (
                1, 'admin@test.com', 'Administrador',
                'hash_prueba', 'ADMINISTRADOR'
            )
        """);

        s.executeUpdate("""
            INSERT INTO conjunto_datos (
                id_empresa, nombre, creado_por
            )
            VALUES (1, 'Ventas', 1)
        """);

        s.executeUpdate("""
            INSERT INTO campo_datos (
                id_conjunto, nombre, clave, tipo_dato, posicion
            )
            VALUES (1, 'Producto', 'producto', 'TEXTO', 1)
        """);

        s.executeUpdate("""
            INSERT INTO registro_datos (
                id_conjunto, id_empresa, creado_por
            )
            VALUES (1, 1, 1)
        """);

        s.executeUpdate("""
            INSERT INTO valor_campo (
                id_registro, id_campo, id_conjunto, valor_texto
            )
            VALUES (1, 1, 1, 'Producto de prueba')
        """);

        try (ResultSet rs = s.executeQuery("""
            SELECT
                r.uuid AS uuid_registro,
                c.uuid AS uuid_campo,
                v.valor_texto
            FROM valor_campo v
            JOIN registro_datos r
                ON r.id_registro = v.id_registro
                AND r.id_conjunto = v.id_conjunto
            JOIN campo_datos c
                ON c.id_campo = v.id_campo
                AND c.id_conjunto = v.id_conjunto
        """)) {
            assertTrue(rs.next());

            assertNotNull(rs.getString("uuid_registro"));
            assertNotNull(rs.getString("uuid_campo"));
            assertEquals(
                "Producto de prueba",
                rs.getString("valor_texto")
            );
        }
    }
}


@Test
void debeGenerarUuidEnEntidadesSecundarias() throws Exception {
    Path archivo = carpetaTemporal.resolve("secundarias_uuid.db");

    Db.iniciar(archivo);

    try (Connection c = Db.abrir();
         Statement s = c.createStatement()) {

        s.executeUpdate("""
            INSERT INTO empresa (nombre)
            VALUES ('Empresa UUID')
        """);

        s.executeUpdate("""
            INSERT INTO usuario (
                id_empresa, email, nombre, hash_contrasena, rol
            )
            VALUES (
                1, 'admin@test.com', 'Administrador',
                'hash_prueba', 'ADMINISTRADOR'
            )
        """);

        s.executeUpdate("""
            INSERT INTO conjunto_datos (
                id_empresa, nombre, creado_por
            )
            VALUES (1, 'Ventas', 1)
        """);

        s.executeUpdate("""
            INSERT INTO campo_datos (
                id_conjunto, nombre, clave, tipo_dato, posicion
            )
            VALUES (1, 'Producto', 'producto', 'TEXTO', 1)
        """);

        s.executeUpdate("""
            INSERT INTO importacion (
                id_conjunto, id_empresa, id_usuario,
                nombre_archivo, formato, estado
            )
            VALUES (1, 1, 1, 'ventas.csv', 'CSV', 'CONFIRMADA')
        """);

        s.executeUpdate("""
            INSERT INTO indicador (
                id_empresa, id_conjunto, nombre,
                tipo_calculo, id_campo, creado_por
            )
            VALUES (1, 1, 'Total', 'CANTIDAD', 1, 1)
        """);

        s.executeUpdate("""
            INSERT INTO analisis_guardado (
                id_empresa, id_usuario, id_conjunto, nombre
            )
            VALUES (1, 1, 1, 'Analisis de ventas')
        """);

        s.executeUpdate("""
            INSERT INTO dashboard (
                id_empresa, id_usuario, nombre
            )
            VALUES (1, 1, 'Dashboard principal')
        """);

        s.executeUpdate("""
            INSERT INTO informe (
                id_empresa, id_usuario, nombre, formato, estado
            )
            VALUES (1, 1, 'Informe de ventas', 'PDF', 'COMPLETADO')
        """);

        s.executeUpdate("""
            INSERT INTO auditoria (
                id_empresa, id_usuario, accion, entidad
            )
            VALUES (1, 1, 'PRUEBA', 'sistema')
        """);

        String[] tablas = {
            "importacion",
            "indicador",
            "analisis_guardado",
            "dashboard",
            "informe",
            "auditoria"
        };

        for (String tabla : tablas) {
            try (ResultSet rs = s.executeQuery(
                "SELECT uuid FROM " + tabla
            )) {
                assertTrue(rs.next(), "Falta registro en " + tabla);

                String uuid = rs.getString("uuid");

                assertNotNull(uuid, "UUID nulo en " + tabla);
                assertFalse(uuid.isBlank(), "UUID vacío en " + tabla);
            }
        }
    }
}

@Test
void debeRechazarDosEmpresasConElMismoCuit() throws Exception {
    Db.iniciar(carpetaTemporal.resolve("cuit_unico.db"));

    try (Connection c = Db.abrir();
         PreparedStatement ps = c.prepareStatement(
             "INSERT INTO empresa(nombre, identificacion, moneda) "
             + "VALUES(?, ?, ?)")) {

        ps.setString(1, "Empresa 1");
        ps.setString(2, "20000000001");
        ps.setString(3, "ARS");
        ps.executeUpdate();

        ps.setString(1, "Empresa 2");
        ps.setString(2, "20000000001");
        ps.setString(3, "ARS");

        assertThrows(
            SQLException.class,
            ps::executeUpdate
        );
    }
}

@Test
void debeAsignarUuidARegistrosExistentesDuranteLaMigracion() throws Exception {
    Path archivo = carpetaTemporal.resolve("registros_antiguos.db");

    // Simula una tabla antigua sin columna UUID.
    try (Connection c = java.sql.DriverManager.getConnection(
            "jdbc:sqlite:" + archivo.toAbsolutePath());
         Statement s = c.createStatement()) {

        s.execute("""
            CREATE TABLE empresa (
                id_empresa INTEGER PRIMARY KEY AUTOINCREMENT,
                nombre TEXT NOT NULL,
                identificacion TEXT,
                moneda TEXT NOT NULL DEFAULT 'ARS',
                zona_horaria TEXT NOT NULL DEFAULT 'America/Argentina/Buenos_Aires',
                creada_en TEXT NOT NULL DEFAULT '2026-01-01',
                activa INTEGER NOT NULL DEFAULT 1
            )
        """);

        s.execute("""
            INSERT INTO empresa (id_empresa, nombre)
            VALUES (10, 'Empresa antigua 1'),
                   (20, 'Empresa antigua 2')
        """);
    }

    Db.iniciar(archivo);

    try (Connection c = Db.abrir();
         Statement s = c.createStatement();
         ResultSet rs = s.executeQuery("""
            SELECT id_empresa, uuid
            FROM empresa
            WHERE id_empresa IN (10, 20)
            ORDER BY id_empresa
         """)) {

        assertTrue(rs.next());
        String uuid1 = rs.getString("uuid");

        assertNotNull(uuid1);
        assertFalse(uuid1.isBlank());

        assertTrue(rs.next());
        String uuid2 = rs.getString("uuid");

        assertNotNull(uuid2);
        assertFalse(uuid2.isBlank());

        assertNotEquals(uuid1, uuid2);
        assertFalse(rs.next());
    }
}

@Test
void debeGenerarUuidAutomaticamenteEnVariasTablas() throws Exception {
    Path archivo = carpetaTemporal.resolve("triggers_uuid.db");

    Db.iniciar(archivo);

    try (Connection c = Db.abrir();
         Statement s = c.createStatement()) {

        s.executeUpdate("""
            INSERT INTO empresa (nombre)
            VALUES ('Empresa Trigger')
        """);

        s.executeUpdate("""
            INSERT INTO usuario (
                id_empresa, email, nombre, hash_contrasena, rol
            )
            VALUES (
                1, 'trigger@test.com', 'Administrador',
                'hash_prueba', 'ADMINISTRADOR'
            )
        """);

        String[] tablas = {"empresa", "usuario"};

        for (String tabla : tablas) {
            try (ResultSet rs = s.executeQuery(
                "SELECT uuid FROM " + tabla + " ORDER BY rowid DESC LIMIT 1"
            )) {
                assertTrue(rs.next(), "No hay registro en " + tabla);

                String uuid = rs.getString("uuid");

                assertNotNull(uuid, "UUID nulo en " + tabla);
                assertFalse(uuid.isBlank(), "UUID vacío en " + tabla);
            }
        }
    }
}

@Test
void debeVerificarIntegridadDeUnaBaseNueva() {
    Path ruta = tempDir.resolve("integridad.db");

    Db.iniciar(ruta);

    assertDoesNotThrow(() -> Db.verificarIntegridad());
}
@TempDir
Path tempDir;


@Test
void debeVerificarClavesForaneasDeUnaBaseNueva() {
    Path ruta = tempDir.resolve("claves_foraneas.db");

    Db.iniciar(ruta);

    assertDoesNotThrow(() -> Db.verificarClavesForaneas());
}

@Test
void debeRevertirTodaLaTransaccionSiOcurreUnError() throws SQLException {
    Path ruta = tempDir.resolve("rollback.db");
    Db.iniciar(ruta);

    assertThrows(RuntimeException.class, () ->
        Db.tx(c -> {
            try (PreparedStatement ps = c.prepareStatement(
                    "INSERT INTO empresa(nombre) VALUES (?)")) {
                ps.setString(1, "Empresa de prueba");
                ps.executeUpdate();
            }

            throw new IllegalStateException("Error simulado");
        })
    );

    long cantidad = Db.con(c -> {
        try (Statement s = c.createStatement();
             ResultSet rs = s.executeQuery(
                     "SELECT COUNT(*) FROM empresa")) {
            return rs.next() ? rs.getLong(1) : 0;
        }
    });

    assertEquals(0, cantidad);
}
}
