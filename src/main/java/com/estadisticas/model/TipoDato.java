package com.estadisticas.model;

public enum TipoDato {
    TEXTO, ENTERO, DECIMAL, FECHA, BOOLEANO;

    public boolean esNumerico() {
        return this == ENTERO || this == DECIMAL;
    }
}
