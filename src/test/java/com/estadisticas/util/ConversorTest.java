package com.estadisticas.util;

import com.estadisticas.model.TipoDato;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;

import static org.junit.jupiter.api.Assertions.*;

class ConversorTest {
    @Test
    void numerosEnDistintosFormatos() {
        assertEquals(1234.56, Conversor.parsear(TipoDato.DECIMAL, "1.234,56"));
        assertEquals(1234.56, Conversor.parsear(TipoDato.DECIMAL, "1,234.56"));
        assertEquals(1234.56, Conversor.parsear(TipoDato.DECIMAL, "1234,56"));
        assertEquals(42L, Conversor.parsear(TipoDato.ENTERO, "42"));
    }

    @Test
    void enteroRechazaDecimales() {
        assertThrows(AppException.class, () -> Conversor.parsear(TipoDato.ENTERO, "4.5"));
    }

    @Test
    void textoNoNumericoSeRechaza() {
        assertThrows(AppException.class, () -> Conversor.parsear(TipoDato.DECIMAL, "abc"));
    }

    @Test
    void fechasIsoYLocal() {
        assertEquals(LocalDate.of(2026, 3, 5), Conversor.parsear(TipoDato.FECHA, "2026-03-05"));
        assertEquals(LocalDate.of(2026, 3, 5), Conversor.parsear(TipoDato.FECHA, "05/03/2026"));
    }

    @Test
    void booleanosYVacios() {
        assertEquals(Boolean.TRUE, Conversor.parsear(TipoDato.BOOLEANO, "Si"));
        assertEquals(Boolean.FALSE, Conversor.parsear(TipoDato.BOOLEANO, "no"));
        assertNull(Conversor.parsear(TipoDato.TEXTO, "   "));
    }
}
