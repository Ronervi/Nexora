package com.estadisticas.model;

public record Conjunto(long id, long idEmpresa, String nombre, String descripcion, boolean archivado) {
    @Override  public String toString() {
        return nombre + (archivado ? " (archivado)" : ""); 
    }    
}
