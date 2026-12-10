
package com.estadisticas.repo;

import com.estadisticas.db.Db;
import com.estadisticas.model.Campo;
import com.estadisticas.model.Rol;
import com.estadisticas.model.Sesion;
import com.estadisticas.model.TipoDato;
import com.estadisticas.model.Usuario;
import com.estadisticas.service.AuthService;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class ConjuntoRepoTest {

    @TempDir
    Path carpetaTemporal;

    private Usuario usuario;

    @BeforeEach
    void prepararBaseDeDatos() {
        Sesion.cerrar();

        Db.iniciar(carpetaTemporal.resolve("prueba.db"));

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
    }

    @AfterEach
    void cerrarSesion() {
        Sesion.cerrar();
    }

    @Test
    void insertarYObtenerConjunto() {
        long id = crearConjunto("Ventas", "Datos de ventas");

        var conjunto = Db.con(c ->
            ConjuntoRepo.obtener(c, usuario.idEmpresa(), id)
        );

        assertNotNull(conjunto);
        assertEquals("Ventas", conjunto.nombre());
        assertEquals("Datos de ventas", conjunto.descripcion());
        assertFalse(conjunto.archivado());
    }

    @Test
    void listarExcluyeConjuntosArchivados() {
        long id = crearConjunto("Clientes", "Base de clientes");

        Db.con(c -> {
            ConjuntoRepo.archivar(c, usuario.idEmpresa(), id, true);
            return null;
        });

        List<?> activos = Db.con(c ->
            ConjuntoRepo.listar(c, usuario.idEmpresa(), false)
        );

        List<?> todos = Db.con(c ->
            ConjuntoRepo.listar(c, usuario.idEmpresa(), true)
        );

        assertTrue(activos.isEmpty());
        assertEquals(1, todos.size());
    }

    @Test
    void restaurarConjuntoArchivado() {
        long id = crearConjunto("Productos", "Catálogo");

        Db.con(c -> {
            ConjuntoRepo.archivar(c, usuario.idEmpresa(), id, true);
            ConjuntoRepo.archivar(c, usuario.idEmpresa(), id, false);
            return null;
        });

        var conjunto = Db.con(c ->
            ConjuntoRepo.obtener(c, usuario.idEmpresa(), id)
        );

        assertNotNull(conjunto);
        assertFalse(conjunto.archivado());

        List<?> activos = Db.con(c ->
            ConjuntoRepo.listar(c, usuario.idEmpresa(), false)
        );

        assertEquals(1, activos.size());
    }

    @Test
    void insertarYListarCamposDeUnConjunto() {
        long idConjunto = crearConjunto("Empleados", "Datos del personal");

        long idCampo = Db.con(c ->
            ConjuntoRepo.insertarCampo(
                c,
                usuario.idEmpresa(),
                idConjunto,
                "Edad",
                "edad",
                TipoDato.ENTERO,
                true,
                false
            )
        );

        List<Campo> campos = Db.con(c ->
            ConjuntoRepo.campos(c, usuario.idEmpresa(), idConjunto, true)
        );

        assertEquals(1, campos.size());

        Campo campo = campos.get(0);

        assertEquals(idCampo, campo.id());
        assertEquals("Edad", campo.nombre());
        assertEquals("edad", campo.clave());
        assertEquals(TipoDato.ENTERO, campo.tipo());
        assertTrue(campo.obligatorio());
        assertFalse(campo.unico());
        assertTrue(campo.activo());
    }

    private long crearConjunto(String nombre, String descripcion) {
        return Db.con(c ->
            ConjuntoRepo.insertar(
                c,
                usuario.idEmpresa(),
                usuario.id(),
                nombre,
                descripcion
            )
        );
    }
}
