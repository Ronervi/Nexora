package com.estadisticas.model;

import java.util.Map;

/** Un registro con sus valores indexados por id de campo. */
public record Fila(long id, Map<Long, Object> valores, String creadoEn, String actualizadoEn) {
    public Object valor(long idCampo) {
        return valores.get(idCampo);
    }
}
