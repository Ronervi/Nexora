package com.estadisticas.service;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.Statement;

import com.estadisticas.db.Db;
import com.estadisticas.model.Sesion;
import com.estadisticas.model.TipoDato;
import com.estadisticas.model.Usuario;
import com.estadisticas.service.AuthService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.io.TempDir;

 class BackupServiceTest {


    @TempDir
Path carpetaTemporal;

@BeforeEach
void preparar() {
    Sesion.cerrar();

    Db.iniciar(carpetaTemporal.resolve("principal.db"));

    AuthService.crearEmpresaConAdmin(
        "Empresa de prueba",
        "20000000001",
        "ARS",
        "Administrador",
        "admin@prueba.com",
        "Prueba123".toCharArray()
    );

    AuthService.login(
        "20000000001",
        "admin@prueba.com",
        "Prueba123".toCharArray()
    );
}

@AfterEach
void cerrarSesion() {
    Sesion.cerrar();
}

@Test
void restaurarDebeRecuperarLaBaseRespaldada() throws Exception {
    // Crear un conjunto y un campo.
    long idConjunto = ConjuntoService.crear(
        "Ventas de prueba",
        "Conjunto para probar respaldos"
    );

    long idCampo = ConjuntoService.crearCampo(
        idConjunto,
        "Producto",
        TipoDato.TEXTO,
        true,
        false
    );

    // Registrar el dato original.
    RegistroService.crear(
        idConjunto,
        java.util.Map.of(idCampo, "Producto original")
    );

    // Crear el respaldo.
    Path respaldo = carpetaTemporal.resolve("respaldo.db");
    BackupService.crear(respaldo);


    var fila = RegistroService.listar(idConjunto).get(0);

    RegistroService.actualizar(
    idConjunto,
    fila.id(),
    java.util.Map.of(idCampo, "Producto modificado")
);

    // Restaurar el respaldo.
    BackupService.restaurar(respaldo);

    // Comprobar que volvió el dato original.
    var registros = RegistroService.listar(idConjunto);

    assertEquals(1, registros.size());
    assertEquals("Producto original", registros.get(0).valor(idCampo));
}

@Test
void restaurarDebeConservarLaBaseActualSiElRespaldoEsInvalido() throws Exception {
    Path respaldoInvalido = carpetaTemporal.resolve("invalido.db");

    Files.writeString(respaldoInvalido, "archivo invalido");

    assertThrows(RuntimeException.class,
        () -> BackupService.restaurar(respaldoInvalido));

    long cantidad = Db.con(c -> {
        try (var ps = c.prepareStatement("SELECT COUNT(*) FROM empresa");
             var rs = ps.executeQuery()) {
            return rs.next() ? rs.getLong(1) : 0;
        }
    });

    assertEquals(1, cantidad);
}

@Test
void crearDebeRechazarComoDestinoLaBaseActiva() {
    Path baseActual = Db.archivo();

    assertThrows(RuntimeException.class,
        () -> BackupService.crear(baseActual));

    assertTrue(Files.exists(baseActual));
    assertDoesNotThrow(() -> Db.verificarIntegridad());
}

@Test
void restaurarDebeRechazarLaBaseActivaComoOrigen() {
    Path baseActual = Db.archivo();

    assertThrows(RuntimeException.class,
        () -> BackupService.restaurar(baseActual));

    assertTrue(Files.exists(baseActual));
}

@Test
void restaurarDebeEliminarCopiaPreventivaSiTieneExito() throws Exception {
    Path respaldo = carpetaTemporal.resolve("respaldo_limpieza.db");
    Path copiaPrevia = Db.archivo().resolveSibling(
        Db.archivo().getFileName() + ".antes_de_restaurar"
    );

    BackupService.crear(respaldo);
    BackupService.restaurar(respaldo);

    assertFalse(Files.exists(copiaPrevia));
}

@Test
void restaurarDebeMantenerLaBaseActualSiElOrigenNoEsValido() throws Exception {
    Path respaldoInvalido = carpetaTemporal.resolve("respaldo_danado.db");

    Files.writeString(respaldoInvalido, "contenido invalido");

    long empresasAntes = Db.con(c -> {
        try (var s = c.createStatement();
             var rs = s.executeQuery("SELECT COUNT(*) FROM empresa")) {
            return rs.next() ? rs.getLong(1) : 0;
        }
    });

    assertThrows(RuntimeException.class,
        () -> BackupService.restaurar(respaldoInvalido));

    long empresasDespues = Db.con(c -> {
        try (var s = c.createStatement();
             var rs = s.executeQuery("SELECT COUNT(*) FROM empresa")) {
            return rs.next() ? rs.getLong(1) : 0;
        }
    });

    assertEquals(empresasAntes, empresasDespues);
}

@Test
void crearDebeConservarRespaldoAnteriorSiFallaLaCreacion() throws Exception {
    Path respaldo = carpetaTemporal.resolve("respaldo_existente.db");

    // Crear un respaldo válido.
    BackupService.crear(respaldo);

    byte[] contenidoAnterior = Files.readAllBytes(respaldo);

    // Crear un directorio temporal no vacío.
    Path temporal = respaldo.resolveSibling(
        respaldo.getFileName() + ".temporal"
    );

    Files.createDirectory(temporal);
    Path archivoInterno = temporal.resolve("bloqueo.txt");
    Files.writeString(archivoInterno, "bloqueo");

    // La creación debe fallar.
    assertThrows(RuntimeException.class,
        () -> BackupService.crear(respaldo));

    // El respaldo anterior debe conservarse intacto.
    assertArrayEquals(contenidoAnterior, Files.readAllBytes(respaldo));

    // Limpiar los archivos de prueba.
    Files.deleteIfExists(archivoInterno);
    Files.deleteIfExists(temporal);
}
    

    @Test 
    void nombreSugeridoDebeTenerFormatoCorrecto() {
        String nombre = BackupService.nombreSugerido();

        assertNotNull(nombre);
        assertTrue(nombre.matches("respaldo_\\d{8}_\\d{6}\\.db"));
    }

    @Test
    void verificarDebeRechazarArchivoInexistente() {
        Path archivo = Path.of("respaldo_inexistente_test.db");

        assertThrows(
        RuntimeException.class,
        () -> BackupService.verificar(archivo)
    );
  }

  @Test
    void verificarDebeAceptarBaseValida() throws Exception {
        Path archivo = Files.createTempFile("respaldo_test_", ".db");

    try {
        try (Connection c = DriverManager.getConnection("jdbc:sqlite:" + archivo);
             Statement s = c.createStatement()) {

            s.execute("""
                CREATE TABLE empresa (
                    id_empresa INTEGER PRIMARY KEY
                )
            """);

            s.execute("""
                CREATE TABLE usuario (
                    id_usuario INTEGER PRIMARY KEY
                )
            """);

            s.execute("""
                CREATE TABLE conjunto_datos (
                    id_conjunto INTEGER PRIMARY KEY
                )
            """);

            s.execute("""
                CREATE TABLE campo_datos (
                    id_campo INTEGER PRIMARY KEY
                )
            """);

            s.execute("""
                CREATE TABLE registro_datos (
                    id_registro INTEGER PRIMARY KEY
                )
            """);

            s.execute("""
                CREATE TABLE valor_campo (
                    id_registro INTEGER,
                    id_campo INTEGER
                )
            """);
        }

        assertDoesNotThrow(() -> BackupService.verificar(archivo));

    } finally {
        Files.deleteIfExists(archivo);
    }
}

@Test
void restaurarDebeRechazarLaCopiaPreventivaComoOrigen() {
    Path baseActual = Db.archivo();

    Path copiaPrevia = baseActual.resolveSibling(
        baseActual.getFileName() + ".antes_de_restaurar"
    );

    assertThrows(
        RuntimeException.class,
        () -> BackupService.restaurar(copiaPrevia)
    );

    assertTrue(Files.exists(baseActual));
    assertDoesNotThrow(() -> Db.verificarIntegridad());
}
}
