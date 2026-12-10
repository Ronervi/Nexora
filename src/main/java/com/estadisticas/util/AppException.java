package com.estadisticas.util;

/** Error de negocio con mensaje comprensible para el usuario. */

public class AppException extends RuntimeException{
    
    public AppException(String mensaje) {
        super(mensaje);
    }

    public AppException(String mensaje, Throwable causa) {
        super(mensaje, causa);
    }
}
