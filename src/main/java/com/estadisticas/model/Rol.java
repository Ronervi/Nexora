package com.estadisticas.model;

import java.util.EnumSet;
import java.util.Set;

public enum Rol {
    ADMINISTRADOR(EnumSet.allOf(Permiso.class)),
    ANALISTA(EnumSet.of(Permiso.CONSULTAR, Permiso.ESCRIBIR_REGISTROS, Permiso.IMPORTAR,
        Permiso.EXPORTAR, Permiso.GESTIONAR_ANALISIS)),
        LECTOR(EnumSet.of(Permiso.CONSULTAR, Permiso.EXPORTAR));

        private final Set<Permiso> permisos;
        Rol(Set<Permiso> p) {
            this.permisos = p;
        }
        public boolean puede(Permiso p) {
            return permisos.contains(p);
        }
}
