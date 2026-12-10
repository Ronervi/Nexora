package com.estadisticas.util;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class HashTest {
    @Test
    void nuncaGuardaTextoPlanoYVerifica() {
        String h = Hash.hashear("secreto123".toCharArray());
        assertFalse(h.contains("secreto123"));
        assertTrue(Hash.verificar("secreto123".toCharArray(), h));
        assertFalse(Hash.verificar("otra".toCharArray(), h));
    }
}
