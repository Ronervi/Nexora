
package com.estadisticas.service;

import com.estadisticas.db.Db;
import com.estadisticas.model.*;
import com.estadisticas.repo.ConjuntoRepo;
import com.estadisticas.repo.ImportacionRepo;
import com.estadisticas.util.AppException;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

class ImportServiceIntegracionTest {

    @TempDir
    Path carpetaTemporal;

    private Usuario usuario;
    private long idConjunto;
    private Campo campoNombre;
    private Campo campoEdad;
    private Map<Integer, Campo> mapeo;

    @BeforeEach
    void preparar() {
        Sesion.cerrar();

        Db.iniciar(carpetaTemporal.resolve("importacion.db"));

        AuthService.crearEmpresaConAdmin(
            "Empresa de prueba",
            "20000000001",
            "ARS",
            "Administrador",
            "admin@prueba.com",
            "Prueba123".toCharArray()
        );

        usuario = AuthService.login(
            "20000000001",
            "admin@prueba.com",
            "Prueba123".toCharArray()
        );

        idConjunto = Db.con(c ->
            ConjuntoRepo.insertar(
                c,
                usuario.idEmpresa(),
                usuario.id(),
                "Empleados",
                "Datos del personal"
            )
        );

        Db.con(c -> {
            ConjuntoRepo.insertarCampo(
                c, usuario.idEmpresa(), idConjunto, "Nombre", "nombre",
                TipoDato.TEXTO, true, false
            );

            ConjuntoRepo.insertarCampo(
                c, usuario.idEmpresa(), idConjunto, "Edad", "edad",
                TipoDato.ENTERO, true, false
            );

            return null;
        });

        List<Campo> campos = Db.con(c ->
            ConjuntoRepo.campos(c, usuario.idEmpresa(), idConjunto, true)
        );

        campoNombre = campos.stream()
            .filter(c -> c.clave().equals("nombre"))
            .findFirst().orElseThrow();

        campoEdad = campos.stream()
            .filter(c -> c.clave().equals("edad"))
            .findFirst().orElseThrow();

        mapeo = new HashMap<>();
        mapeo.put(0, campoNombre);
        mapeo.put(1, campoEdad);
    }

    @AfterEach
    void cerrarSesion() {
        Sesion.cerrar();
    }

    @Test
    void previsualizarDetectaFilasValidasYErroneas() {
        ImportService.Tabla tabla = tablaConErrores();

        ImportService.Previa previa = ImportService.previsualizar(
            idConjunto,
            tabla,
            mapeo,
            ImportService.Politica.OMITIR_ERRONEAS
        );

        assertEquals(2, previa.leidas());
        assertEquals(1, previa.vacias());
        assertEquals(1, previa.validas().size());
        assertEquals(1, previa.errores().size());

        assertEquals(3, previa.errores().get(0).fila());
    }

    @Test
    void confirmarImportaSoloLasFilasValidas() {
        ImportService.Previa previa = ImportService.previsualizar(
            idConjunto,
            tablaConErrores(),
            mapeo,
            ImportService.Politica.OMITIR_ERRONEAS
        );

        ImportService.Resultado resultado =
            ImportService.confirmar(
                previa,
                "empleados.csv",
                "CSV"
            );

        assertEquals(1, resultado.importadas());
        assertEquals(1, resultado.rechazadas());

        List<Fila> registros = RegistroService.listar(idConjunto);

        assertEquals(1, registros.size());
        assertEquals(
            "Ana",
            registros.get(0).valores().get(campoNombre.id())
        );
        assertEquals(
            25L,
            registros.get(0).valores().get(campoEdad.id())
        );

        List<ImportacionRepo.Entrada> historial =
            ImportService.historial(idConjunto);

        assertEquals(1, historial.size());
        assertEquals("empleados.csv", historial.get(0).archivo());
        assertEquals("CSV", historial.get(0).formato());
        assertEquals("CONFIRMADA", historial.get(0).estado());
        assertEquals(2, historial.get(0).leidas());
        assertEquals(1, historial.get(0).importadas());
        assertEquals(1, historial.get(0).rechazadas());
    }

    @Test
    void cancelarSiHayErroresNoGuardaRegistros() {
        ImportService.Previa previa = ImportService.previsualizar(
            idConjunto,
            tablaConErrores(),
            mapeo,
            ImportService.Politica.CANCELAR_SI_HAY_ERRORES
        );

        AppException error = assertThrows(
            AppException.class,
            () -> ImportService.confirmar(
                previa,
                "empleados.csv",
                "CSV"
            )
        );

        assertTrue(error.getMessage().contains("no se importo"));

        assertTrue(RegistroService.listar(idConjunto).isEmpty());

        List<ImportacionRepo.Entrada> historial =
            ImportService.historial(idConjunto);

        assertEquals(1, historial.size());
        assertEquals("CANCELADA", historial.get(0).estado());
        assertEquals(0, historial.get(0).importadas());
    }

    @Test
    void rechazarPrevisualizacionSinMapearCampoObligatorio() {
        Map<Integer, Campo> mapeoIncompleto = Map.of(
            0, campoNombre
        );

        AppException error = assertThrows(
            AppException.class,
            () -> ImportService.previsualizar(
                idConjunto,
                new ImportService.Tabla(
                    List.of("Nombre"),
                    List.of(List.of("Ana"))
                ),
                mapeoIncompleto,
                ImportService.Politica.OMITIR_ERRONEAS
            )
        );

        assertTrue(error.getMessage().contains("obligatorio"));
    }

    @Test
    void impedirImportacionEnConjuntoArchivado() {
        Db.con(c -> {
            ConjuntoRepo.archivar(
                c,
                usuario.idEmpresa(),
                idConjunto,
                true
            );
            return null;
        });

        AppException error = assertThrows(
            AppException.class,
            () -> ImportService.previsualizar(
                idConjunto,
                new ImportService.Tabla(
                    List.of("Nombre", "Edad"),
                    List.of(List.of("Ana", "25"))
                ),
                mapeo,
                ImportService.Politica.OMITIR_ERRONEAS
            )
        );

        assertTrue(error.getMessage().contains("archivado"));
    }

    @Test
    void cancelarImportacionRegistraElHistorialSinGuardarDatos() {
        ImportService.Previa previa = ImportService.previsualizar(
            idConjunto,
            new ImportService.Tabla(
                List.of("Nombre", "Edad"),
                List.of(List.of("Ana", "25"))
            ),
            mapeo,
            ImportService.Politica.OMITIR_ERRONEAS
        );

        ImportService.cancelar(
            previa,
            "empleados.csv",
            "CSV"
        );

        assertTrue(RegistroService.listar(idConjunto).isEmpty());

        List<ImportacionRepo.Entrada> historial =
            ImportService.historial(idConjunto);

        assertEquals(1, historial.size());
        assertEquals("CANCELADA", historial.get(0).estado());
        assertEquals(0, historial.get(0).importadas());
    }

    @Test
void previsualizarRechazaValoresDuplicadosEnCamposUnicos() {
    long idLegajo = ConjuntoService.crearCampo(
        idConjunto,
        "Legajo",
        TipoDato.TEXTO,
        true,
        true
    );

    Campo campoLegajo = ConjuntoService.campos(idConjunto, true)
        .stream()
        .filter(c -> c.id() == idLegajo)
        .findFirst()
        .orElseThrow();

    RegistroService.crear(
        idConjunto,
        Map.of(
            campoNombre.id(), "Ana",
            campoEdad.id(), "25",
            idLegajo, "100"
        )
    );

    Map<Integer, Campo> mapeoCompleto = Map.of(
        0, campoNombre,
        1, campoEdad,
        2, campoLegajo
    );

    ImportService.Previa previa = ImportService.previsualizar(
        idConjunto,
        new ImportService.Tabla(
            List.of("Nombre", "Edad", "Legajo"),
            List.of(
                List.of("Luis", "30", "100"),
                List.of("Pedro", "28", "200")
            )
        ),
        mapeoCompleto,
        ImportService.Politica.OMITIR_ERRONEAS
    );

    assertEquals(1, previa.validas().size());
    assertEquals(1, previa.errores().size());
    assertTrue(
        previa.errores().get(0).motivo().contains("valor duplicado")
    );
}

    private ImportService.Tabla tablaConErrores() {
        return new ImportService.Tabla(
            List.of("Nombre", "Edad"),
            List.of(
                List.of("Ana", "25"),
                List.of("Luis", "no es un numero"),
                List.of("", "")
            )
        );
    }
}

