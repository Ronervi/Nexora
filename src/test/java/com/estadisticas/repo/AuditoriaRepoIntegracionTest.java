package com.estadisticas.repo;

import com.estadisticas.db.Db;
import com.estadisticas.model.Sesion;
import com.estadisticas.model.Usuario;
import com.estadisticas.service.AuthService;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class AuditoriaRepoIntegracionTest {

    @TempDir
    Path carpetaTemporal;

    private Usuario empresa1;
    private Usuario empresa2;

    @BeforeEach
    void prepararBaseDeDatos() {
        Sesion.cerrar();

        Db.iniciar(carpetaTemporal.resolve("auditoria.db"));

        AuthService.crearEmpresaConAdmin(
            "Empresa Uno",
            "20000000001",
            "ARS",
            "Administrador Uno",
            "admin1@prueba.com",
            "Prueba123".toCharArray()
        );

        empresa1 = AuthService.login(
            "20000000001",
            "admin1@prueba.com",
            "Prueba123".toCharArray()
        );

        Sesion.cerrar();

        AuthService.crearEmpresaConAdmin(
            "Empresa Dos",
            "27000000006",
            "ARS",
            "Administrador Dos",
            "admin2@prueba.com",
            "Prueba123".toCharArray()
        );

        empresa2 = AuthService.login(
            "27000000006",
            "admin2@prueba.com",
            "Prueba123".toCharArray()
        );

        Sesion.cerrar();
    }

    @AfterEach
    void cerrarSesion() {
        Sesion.cerrar();
    }

    @Test
    void cadaEmpresaSoloPuedeConsultarSuAuditoria() {

        Db.tx(c -> {
            AuditoriaRepo.registrar(
                c,
                empresa1.idEmpresa(),
                empresa1.id(),
                "CREAR",
                "conjunto",
                1L,
                "{\"nombre\":\"Datos empresa uno\"}"
            );

            AuditoriaRepo.registrar(
                c,
                empresa2.idEmpresa(),
                empresa2.id(),
                "CREAR",
                "conjunto",
                2L,
                "{\"nombre\":\"Datos empresa dos\"}"
            );

            return null;
        });

        List<AuditoriaRepo.Entrada> registrosEmpresa1 = Db.con(c ->
            AuditoriaRepo.listar(c, empresa1.idEmpresa(), 100)
        );

        List<AuditoriaRepo.Entrada> registrosEmpresa2 = Db.con(c ->
            AuditoriaRepo.listar(c, empresa2.idEmpresa(), 100)
        );

        assertTrue(registrosEmpresa1.stream().anyMatch(
    e -> e.detalle() != null
        && e.detalle().contains("Datos empresa uno")
));

assertTrue(registrosEmpresa2.stream().anyMatch(
    e -> e.detalle() != null
        && e.detalle().contains("Datos empresa dos")
));

assertFalse(registrosEmpresa1.stream().anyMatch(
    e -> e.detalle() != null
        && e.detalle().contains("Datos empresa dos")
));

assertFalse(registrosEmpresa2.stream().anyMatch(
    e -> e.detalle() != null
        && e.detalle().contains("Datos empresa uno")
));
    }
}