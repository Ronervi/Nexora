
package com.estadisticas.service;

import com.estadisticas.db.Db;
import com.estadisticas.model.*;
import com.estadisticas.repo.AnalisisRepo;
import com.estadisticas.repo.ConjuntoRepo;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

class EstadisticaServiceIntegracionTest {

    @TempDir
    Path carpetaTemporal;

    private Usuario usuario;
    private long idConjunto;
    private Campo campoEdad;
    private Campo campoNombre;

    @BeforeEach
    void preparar() {
        Sesion.cerrar();

        Db.iniciar(carpetaTemporal.resolve("estadisticas.db"));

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
            .findFirst().orElseThrow();

        campoNombre = campos.stream()
            .filter(c -> c.clave().equals("nombre"))
            .findFirst().orElseThrow();

        agregarRegistro("25", "Ana");
        agregarRegistro("35", "Luis");
        agregarRegistro("45", "Marta");
    }

    @AfterEach
    void cerrarSesion() {
        Sesion.cerrar();
    }

    @Test
    void calcularResumenEstadisticoTotal() {
        EstadisticaService.Parametros parametros =
            new EstadisticaService.Parametros(
                idConjunto,
                campoEdad.id(),
                null,
                EstadisticaService.Periodo.NINGUNO,
                EstadisticaService.Funcion.PROMEDIO,
                List.of()
            );

        EstadisticaService.Analisis resultado =
            EstadisticaService.analizar(parametros);

        EstadisticaService.Resumen resumen = resultado.total();

        assertEquals(3, resumen.registros());
        assertEquals(3, resumen.validos());
        assertEquals(0, resumen.ignorados());

        assertEquals(105.0, resumen.suma(), 0.001);
        assertEquals(35.0, resumen.promedio(), 0.001);
        assertEquals(35.0, resumen.mediana(), 0.001);
        assertEquals(25.0, resumen.minimo(), 0.001);
        assertEquals(45.0, resumen.maximo(), 0.001);

        assertEquals(3, resultado.registrosFiltrados());
    }

    @Test
    void agruparRegistrosPorCampo() {
        EstadisticaService.Parametros parametros =
            new EstadisticaService.Parametros(
                idConjunto,
                campoEdad.id(),
                campoNombre.id(),
                EstadisticaService.Periodo.NINGUNO,
                EstadisticaService.Funcion.SUMA,
                List.of()
            );

        EstadisticaService.Analisis resultado =
            EstadisticaService.analizar(parametros);

        assertEquals(3, resultado.grupos().size());

        // Los grupos se ordenan por valor descendente.
        assertEquals("Marta", resultado.grupos().get(0).etiqueta());
        assertEquals(45.0, resultado.grupos().get(0).valor(), 0.001);

        assertEquals("Luis", resultado.grupos().get(1).etiqueta());
        assertEquals(35.0, resultado.grupos().get(1).valor(), 0.001);

        assertEquals("Ana", resultado.grupos().get(2).etiqueta());
        assertEquals(25.0, resultado.grupos().get(2).valor(), 0.001);
    }

    @Test
    void aplicarFiltroPorIgualdad() {
        EstadisticaService.Filtro filtro =
            new EstadisticaService.Filtro(
                campoNombre.id(),
                EstadisticaService.Op.IGUAL,
                "Ana",
                null
            );

        EstadisticaService.Parametros parametros =
            new EstadisticaService.Parametros(
                idConjunto,
                campoEdad.id(),
                null,
                EstadisticaService.Periodo.NINGUNO,
                EstadisticaService.Funcion.SUMA,
                List.of(filtro)
            );

        EstadisticaService.Analisis resultado =
            EstadisticaService.analizar(parametros);

        assertEquals(1, resultado.registrosFiltrados());
        assertEquals(1, resultado.total().registros());
        assertEquals(25.0, resultado.total().suma(), 0.001);
    }

    @Test
    void guardarListarYEliminarAnalisis() {
        String filtrosJson = "{\"campo\":\"nombre\",\"operador\":\"IGUAL\"}";
        String parametrosJson = "{\"funcion\":\"SUMA\",\"periodo\":\"NINGUNO\"}";

        Db.con(c -> {
            AnalisisRepo.guardar(
                c,
                usuario.idEmpresa(),
                usuario.id(),
                idConjunto,
                "Análisis de edades",
                filtrosJson,
                parametrosJson
            );
            return null;
        });

        List<AnalisisRepo.Entrada> guardados = Db.con(c ->
            AnalisisRepo.listar(
                c,
                usuario.idEmpresa(),
                idConjunto
            )
        );

        assertEquals(1, guardados.size());

        AnalisisRepo.Entrada entrada = guardados.get(0);

        assertEquals("Análisis de edades", entrada.nombre());
        assertEquals(idConjunto, entrada.idConjunto());
        assertEquals(filtrosJson, entrada.filtrosJson());
        assertEquals(parametrosJson, entrada.parametrosJson());

        Db.con(c -> {
            AnalisisRepo.eliminar(
                c,
                usuario.idEmpresa(),
                entrada.id()
            );
            return null;
        });

        List<AnalisisRepo.Entrada> restantes = Db.con(c ->
            AnalisisRepo.listar(
                c,
                usuario.idEmpresa(),
                idConjunto
            )
        );

        assertTrue(restantes.isEmpty());
    }

    private void agregarRegistro(String edad, String nombre) {
        Map<Long, String> valores = new HashMap<>();
        valores.put(campoEdad.id(), edad);
        valores.put(campoNombre.id(), nombre);

        RegistroService.crear(idConjunto, valores);
    }
}

