package com.estadisticas.model;

public record Campo(long id, long idConjunto, String nombre, String clave, TipoDato tipo,
    boolean obligatorio, boolean unico, int posicion, boolean activo) {
        @Override public String toString() {
            return nombre + " [" + tipo + "]";
        }   
}
