package com.estadisticas.service;

import com.estadisticas.service.EstadisticaService.Resumen;
import com.estadisticas.service.EstadisticaService.Variacion;
import org.junit.jupiter.api.Test;

import java.util.Arrays;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/** Criterios de aceptacion CA-04 y CA-05 del SRS. */
class EstadisticaServiceTest {

    @Test
    void ca04_estadisticasBasicas() {
        Resumen r = EstadisticaService.resumir(List.of(10.0, 20.0, 30.0));
        assertEquals(3, r.registros());
        assertEquals(60.0, r.suma());
        assertEquals(20.0, r.promedio());
        assertEquals(20.0, r.mediana());
        assertEquals(10.0, r.minimo());
        assertEquals(30.0, r.maximo());
    }

    @Test
    void medianaConCantidadPar() {
        assertEquals(25.0, EstadisticaService.resumir(List.of(10.0, 20.0, 30.0, 40.0)).mediana());
    }

    @Test
    void nulosSeIgnoranPeroSeInforman() {
        Resumen r = EstadisticaService.resumir(Arrays.asList(10.0, null, 30.0));
        assertEquals(3, r.registros());
        assertEquals(2, r.validos());
        assertEquals(1, r.ignorados());
        assertEquals(20.0, r.promedio());
    }

    @Test
    void sinDatosNoCalculaNada() {
        Resumen r = EstadisticaService.resumir(List.of());
        assertNull(r.promedio());
        assertNull(r.mediana());
    }

    @Test
    void ca05_variacionPorcentual() {
        Variacion v = EstadisticaService.variacion(100, 120);
        assertEquals(20.0, v.porcentual());
        assertEquals(20.0, v.absoluta());
        assertNull(v.aviso());
    }

    @Test
    void ca05_valorInicialCeroNoEsCalculable() {
        Variacion v = EstadisticaService.variacion(0, 50);
        assertNull(v.porcentual());
        assertNotNull(v.aviso());
    }
}
