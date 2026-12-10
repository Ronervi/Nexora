package com.estadisticas.model;

public record Usuario(long id, long idEmpresa, String email, String nombre, Rol rol, boolean activo) {
    @Override public String toString() {
        return nombre + " <" + email + ">";
    }
    
}
