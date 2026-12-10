
package com.estadisticas.repo;

import com.estadisticas.db.Db;
import com.estadisticas.model.Campo;
import com.estadisticas.model.Fila;
import com.estadisticas.model.Sesion;
import com.estadisticas.model.TipoDato;
import com.estadisticas.model.Usuario;
import com.estadisticas.service.AuthService;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

class RegistroRepoTest {

    @TempDir
    Path carpetaTemporal;

    private Usuario usuario;
    private long idConjunto;
    private Campo campoEdad;
    private Campo campoNombre;

    @BeforeEach
    void prepararBaseDeDatos() {
        Sesion.cerrar();

        Db.iniciar(carpetaTemporal.resolve("registros.db"));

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
            .findFirst()
            .orElseThrow();

        campoNombre = campos.stream()
            .filter(c -> c.clave().equals("nombre"))
            .findFirst()
            .orElseThrow();
    }

    @AfterEach
    void cerrarSesion() {
        Sesion.cerrar();
    }

    @Test
    void insertarYListarRegistro() {
        long id = insertarRegistro(25L, "Ana");

        Map<Long, Campo> campos = mapaCampos();

        List<Fila> filas = Db.con(c ->
            RegistroRepo.listar(c, usuario.idEmpresa(), idConjunto, campos)
        );

        assertEquals(1, filas.size());

        Fila fila = filas.get(0);

        assertEquals(id, fila.id());
        assertEquals(25L, fila.valores().get(campoEdad.id()));
        assertEquals("Ana", fila.valores().get(campoNombre.id()));
    }

    @Test
    void reemplazarValoresDeRegistro() {
        long id = insertarRegistro(25L, "Ana");

        Map<Campo, Object> nuevosValores = new HashMap<>();
        nuevosValores.put(campoEdad, 30L);
        nuevosValores.put(campoNombre, "Laura");

        Db.tx(c -> {
            RegistroRepo.reemplazarValores(
                c,
                usuario.idEmpresa(),
                idConjunto,
                id,
                nuevosValores
            );
            return null;
        });

        List<Fila> filas = Db.con(c ->
            RegistroRepo.listar(
                c,
                usuario.idEmpresa(),
                idConjunto,
                mapaCampos()
            )
        );

        assertEquals(1, filas.size());
        assertEquals(30L, filas.get(0).valores().get(campoEdad.id()));
        assertEquals("Laura", filas.get(0).valores().get(campoNombre.id()));
    }

    @Test
    void eliminarRegistro() {
        long id = insertarRegistro(25L, "Ana");

        Db.tx(c -> {
            RegistroRepo.eliminar(c, usuario.idEmpresa(), idConjunto, id);
            return null;
        });

        List<Fila> filas = Db.con(c ->
            RegistroRepo.listar(
                c,
                usuario.idEmpresa(),
                idConjunto,
                mapaCampos()
            )
        );

        assertTrue(filas.isEmpty());
    }

    @Test
    void obtenerValoresExistentesDeUnCampo() {
        insertarRegistro(25L, "Ana");
        insertarRegistro(30L, "Laura");

        Set<Object> valores = Db.con(c ->
            RegistroRepo.valoresExistentes(c, usuario.idEmpresa(), campoEdad)
        );

        assertEquals(2, valores.size());
        assertTrue(valores.contains(25L));
        assertTrue(valores.contains(30L));
    }

    @Test
    void insertarRegistroConValoresDeDistintosTipos() {
        long id = insertarRegistro(40L, "Carlos");

        List<Fila> filas = Db.con(c ->
            RegistroRepo.listar(
                c,
                usuario.idEmpresa(),
                idConjunto,
                mapaCampos()
            )
        );

        Fila fila = filas.stream()
            .filter(f -> f.id() == id)
            .findFirst()
            .orElseThrow();

        assertInstanceOf(Long.class, fila.valores().get(campoEdad.id()));
        assertInstanceOf(String.class, fila.valores().get(campoNombre.id()));
    }

    private long insertarRegistro(long edad, String nombre) {
        Map<Campo, Object> valores = new HashMap<>();
        valores.put(campoEdad, edad);
        valores.put(campoNombre, nombre);

        return Db.tx(c ->
            RegistroRepo.insertar(
                c,
                usuario.idEmpresa(),
                idConjunto,
                usuario.id(),
                valores
            )
        );
    }

    private Map<Long, Campo> mapaCampos() {
        Map<Long, Campo> mapa = new HashMap<>();
        mapa.put(campoEdad.id(), campoEdad);
        mapa.put(campoNombre.id(), campoNombre);
        return mapa;
    }
}
