package com.estadisticas.util;

public final class Cuit {
    
    private Cuit() {}

    public static String normalizar(String identificacion) {
        if (identificacion == null) {
            return "";
        }

        return identificacion.replaceAll("[^0-9]", "");
    }

    public static boolean esValido(String identificacion) {
        String cuit = normalizar(identificacion);

        if (!cuit.matches("\\d{11}")) {
            return false;
        }

        int[] multiplicadores = {5, 4, 3, 2, 7, 6, 5, 4, 3, 2};

        int suma = 0;

        for (int i = 0; i < 10; i++) {
            suma += Character.getNumericValue(cuit.charAt(i))
            * multiplicadores[i];
        }

        int resto = 11 - (suma % 11);
        int digito;

        if (resto == 11) {
            digito = 0;
        } else if (resto == 10) {
            digito = 9;
        } else {
            digito = resto;
        }

        return digito == Character.getNumericValue(cuit.charAt(10));
    }
}
