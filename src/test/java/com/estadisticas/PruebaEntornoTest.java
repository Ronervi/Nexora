package com.estadisticas;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

public class PruebaEntornoTest {

    @Test 
    void comprobarQueJunitFunciona() {
        assertTrue(true);
    }

    @Test 
    void comprobarCalculosBasicos() {
        assertEquals(60.0, 10.0 + 20.0 + 30.0);
        assertEquals(20.0, (10.0 + 20.0 + 30.0) / 3);
    }
    
}
