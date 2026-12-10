
package com.estadisticas.service;

import com.estadisticas.db.Db;
import com.estadisticas.model.*;
import com.estadisticas.repo.ConjuntoRepo;
import com.estadisticas.repo.AuditoriaRepo;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;
import com.estadisticas.util.AppException;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

class RegistroServiceTest {

    @TempDir
    Path carpetaTemporal;

    private Usuario usuario;
    private long idConjunto;
    private Campo campoEdad;
    private Campo campoNombre;

    @BeforeEach
    void preparar() {
        Sesion.cerrar();

        Db.iniciar(carpetaTemporal.resolve("servicio.db"));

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
                c, usuario.idEmpresa(), usuario.id(),
                "Empleados", "Datos del personal"
            )
        );

        Db.con(c -> {
            ConjuntoRepo.insertarCampo(
                c, usuario.idEmpresa(), idConjunto, "Edad", "edad",
                TipoDato.ENTERO, true, false
            );

            ConjuntoRepo.insertarCampo(
                c, usuario.idEmpresa(), idConjunto, "Nombre", "nombre",
                TipoDato.TEXTO, true, false
            );

            return null;
        });

        List<Campo> campos = Db.con(c ->
            ConjuntoRepo.campos(c, usuario.idEmpresa(), idConjunto, true)
        );

        campoEdad = campos.stream()
            .filter(c -> c.clave().equals("edad"))
            .findFirst().orElseThrow();

        campoNombre = campos.stream()
            .filter(c -> c.clave().equals("nombre"))
            .findFirst().orElseThrow();
    }

    @AfterEach
    void cerrar() {
        Sesion.cerrar();
    }

    @Test
    void crearYConsultarRegistro() {
        long id = RegistroService.crear(
            idConjunto, textos("25", "Ana")
        );

        List<Fila> filas = RegistroService.listar(idConjunto);

        assertEquals(1, filas.size());
        assertEquals(id, filas.get(0).id());
        assertEquals(25L, filas.get(0).valores().get(campoEdad.id()));
        assertEquals("Ana", filas.get(0).valores().get(campoNombre.id()));
    }

    @Test
    void rechazarCampoObligatorioVacio() {
        Map<Long, String> datos = textos("", "Ana");

        AppException error = assertThrows(
            AppException.class,
            () -> RegistroService.crear(idConjunto, datos)
        );

        assertTrue(error.getMessage().contains("obligatorio"));
    }

    @Test
    void rechazarValorEnteroInvalido() {
        Map<Long, String> datos = textos("veinticinco", "Ana");

        assertThrows(
            AppException.class,
            () -> RegistroService.crear(idConjunto, datos)
        );

        assertTrue(RegistroService.listar(idConjunto).isEmpty());
    }

    @Test
    void actualizarRegistro() {
        long id = RegistroService.crear(
            idConjunto, textos("25", "Ana")
        );

        RegistroService.actualizar(
            idConjunto, id, textos("30", "Laura")
        );

        Fila fila = RegistroService.listar(idConjunto).get(0);

        assertEquals(30L, fila.valores().get(campoEdad.id()));
        assertEquals("Laura", fila.valores().get(campoNombre.id()));
    }

    @Test
    void eliminarRegistro() {
        long id = RegistroService.crear(
            idConjunto, textos("25", "Ana")
        );

        RegistroService.eliminar(idConjunto, id);

        assertTrue(RegistroService.listar(idConjunto).isEmpty());
    }

    @Test
    void registrarOperacionesEnAuditoria() {
        long id = RegistroService.crear(
            idConjunto, textos("25", "Ana")
        );

        RegistroService.actualizar(
            idConjunto, id, textos("30", "Laura")
        );

        RegistroService.eliminar(idConjunto, id);

        List<AuditoriaRepo.Entrada> entradas = Db.con(c ->
            AuditoriaRepo.listar(c, usuario.idEmpresa(), 100)
        );

        assertTrue(entradas.stream().anyMatch(
            e -> e.accion().equals("CREAR")
                && e.entidad().equals("registro_datos")
        ));

        assertTrue(entradas.stream().anyMatch(
            e -> e.accion().equals("MODIFICAR")
                && e.entidad().equals("registro_datos")
        ));

        assertTrue(entradas.stream().anyMatch(
            e -> e.accion().equals("ELIMINAR")
                && e.entidad().equals("registro_datos")
        ));
    }

    @Test
    void impedirModificarConjuntoArchivado() {
        long id = RegistroService.crear(
            idConjunto, textos("25", "Ana")
        );

        Db.con(c -> {
            ConjuntoRepo.archivar(c, usuario.idEmpresa(), idConjunto, true);
            return null;
        });

        AppException error = assertThrows(
            AppException.class,
            () -> RegistroService.actualizar(
                idConjunto, id, textos("30", "Laura")
            )
        );

        assertTrue(error.getMessage().contains("archivado"));
    }

    private Map<Long, String> textos(String edad, String nombre) {
        Map<Long, String> datos = new HashMap<>();
        datos.put(campoEdad.id(), edad);
        datos.put(campoNombre.id(), nombre);
        return datos;
    }
}
