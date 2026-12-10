
package com.estadisticas.service;

import com.estadisticas.db.Db;
import com.estadisticas.model.*;
import com.estadisticas.repo.AuditoriaRepo;
import com.estadisticas.util.AppException;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class AuthServiceTest {

    @TempDir
    Path carpetaTemporal;

    private Usuario admin;

    @BeforeEach
    void preparar() {
        Sesion.cerrar();

        Db.iniciar(carpetaTemporal.resolve("auth.db"));

        AuthService.crearEmpresaConAdmin(
            "Empresa de prueba",
            "20000000001",
            "ARS",
            "Administrador",
            "admin@prueba.com",
            "Prueba123".toCharArray()
        );

        admin = AuthService.login(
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
    void crearEmpresaYAdministradorInicial() {
        assertTrue(AuthService.hayEmpresa());
        assertNotNull(admin);
        assertEquals("admin@prueba.com", admin.email());
        assertEquals(Rol.ADMINISTRADOR, admin.rol());
        assertTrue(admin.activo());
    }

    @Test
    void rechazarContrasenaIncorrecta() {
        AuthService.logout();

        AppException error = assertThrows(
            AppException.class,
            () -> AuthService.login(
                "20000000001",
                "admin@prueba.com",
                "Incorrecta123".toCharArray()
            )
        );

        assertTrue(error.getMessage().contains("Credenciales"));
        assertFalse(Sesion.activa());
    }

    @Test
    void crearYListarUsuario() {
        AuthService.crearUsuario(
            "Analista",
            "analista@prueba.com",
            "Analista123".toCharArray(),
            Rol.ANALISTA
        );

        List<Usuario> usuarios = AuthService.listarUsuarios();

        assertEquals(2, usuarios.size());

        Usuario analista = usuarios.stream()
            .filter(u -> u.email().equals("analista@prueba.com"))
            .findFirst()
            .orElseThrow();

        assertEquals("Analista", analista.nombre());
        assertEquals(Rol.ANALISTA, analista.rol());
        assertTrue(analista.activo());
    }

    @Test
    void modificarYDesactivarUsuario() {
        AuthService.crearUsuario(
            "Lector",
            "lector@prueba.com",
            "Lector123".toCharArray(),
            Rol.LECTOR
        );

        Usuario lector = AuthService.listarUsuarios().stream()
            .filter(u -> u.email().equals("lector@prueba.com"))
            .findFirst()
            .orElseThrow();

        AuthService.modificarUsuario(
            lector,
            "Lector actualizado",
            Rol.ANALISTA,
            false
        );

        Usuario actualizado = AuthService.listarUsuarios().stream()
            .filter(u -> u.id() == lector.id())
            .findFirst()
            .orElseThrow();

        assertEquals("Lector actualizado", actualizado.nombre());
        assertEquals(Rol.ANALISTA, actualizado.rol());
        assertFalse(actualizado.activo());
    }

    @Test
    void impedirDesactivarUltimoAdministrador() {
        AppException error = assertThrows(
            AppException.class,
            () -> AuthService.modificarUsuario(
                admin,
                "Administrador",
                Rol.ANALISTA,
                false
            )
        );

        assertTrue(error.getMessage().contains("administrador"));

        Usuario actual = AuthService.listarUsuarios().stream()
            .filter(u -> u.id() == admin.id())
            .findFirst()
            .orElseThrow();

        assertTrue(actual.activo());
        assertEquals(Rol.ADMINISTRADOR, actual.rol());
    }

    @Test
    void lectorNoPuedeGestionarUsuarios() {
        AuthService.crearUsuario(
            "Lector",
            "lector@prueba.com",
            "Lector123".toCharArray(),
            Rol.LECTOR
        );

        AuthService.logout();

        AuthService.login(
            "20000000001",
            "lector@prueba.com",
            "Lector123".toCharArray()
        );

        assertThrows(
            AppException.class,
            () -> AuthService.crearUsuario(
                "Otro usuario",
                "otro@prueba.com",
                "Otro12345".toCharArray(),
                Rol.ANALISTA
            )
        );
    }

    @Test
    void cambiarContrasena() {
        AuthService.cambiarContrasena(
            admin,
            "NuevaClave123".toCharArray()
        );

        AuthService.logout();

        assertThrows(
            AppException.class,
            () -> AuthService.login(
                "20000000001",
                "admin@prueba.com",
                "Prueba123".toCharArray()
            )
        );

        Usuario nuevoLogin = AuthService.login(
            "20000000001",
            "admin@prueba.com",
            "NuevaClave123".toCharArray()
        );

        assertNotNull(nuevoLogin);
        assertEquals(admin.id(), nuevoLogin.id());
    }

    @Test
    void actualizarDatosEmpresa() {
        AuthService.actualizarEmpresa(
            "Empresa actualizada",
            "20000000019",
            "USD",
            "America/Argentina/Buenos_Aires"
        );

        Empresa empresa = AuthService.empresa();

        assertEquals("Empresa actualizada", empresa.nombre());
        assertEquals("20000000019", empresa.identificacion());
        assertEquals("USD", empresa.moneda());
        assertEquals(
            "America/Argentina/Buenos_Aires",
            empresa.zonaHoraria()
        );
    }

    @Test
    void registrarOperacionesEnAuditoria() {
        AuthService.crearUsuario(
            "Analista",
            "analista@prueba.com",
            "Analista123".toCharArray(),
            Rol.ANALISTA
        );

        AuthService.actualizarEmpresa(
            "Empresa modificada",
            "20000000028",
            "ARS",
            "America/Argentina/Buenos_Aires"
        );

        List<AuditoriaRepo.Entrada> entradas = Db.con(c ->
            AuditoriaRepo.listar(c, admin.idEmpresa(), 100)
        );

        assertTrue(entradas.stream().anyMatch(
            e -> e.accion().equals("CREAR")
                && e.entidad().equals("usuario")
        ));

        assertTrue(entradas.stream().anyMatch(
            e -> e.accion().equals("MODIFICAR")
                && e.entidad().equals("empresa")
        ));
    }

    @Test
    void rechazarDatosInvalidosAlCrearUsuario() {
        assertThrows(
            AppException.class,
            () -> AuthService.crearUsuario(
                "",
                "invalido",
                "123".toCharArray(),
                Rol.ANALISTA
            )
        );

        assertEquals(1, AuthService.listarUsuarios().size());
    }
}
