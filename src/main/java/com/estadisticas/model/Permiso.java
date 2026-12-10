package com.estadisticas.model;

public enum Permiso {
    CONSULTAR("consultar datos"),
    ESCRIBIR_REGISTROS("crear, modificar o eliminar registros"),
    IMPORTAR("importar archivos"),
    EXPORTAR("exportar datos e informes"),
    GESTIONAR_ANALISIS("guardar analisis"),
    GESTIONAR_CONJUNTOS("administrar conjuntos de datos y campos"),
    GESTIONAR_USUARIOS("administrar usuarios"),
    CONFIGURAR_EMPRESA("configurar la empresa"),
    RESPALDO("generar o restaurar copias de seguridad"),
    VER_AUDITORIA("consultar la auditoria");

    public final String descripcion;
    Permiso(String d) {
        this.descripcion = d;
    }
}
