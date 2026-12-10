package com.estadisticas.config;

import java.util.prefs.Preferences;

public final class TemaManager {
    
    private static final Preferences PREFS =
    Preferences.userNodeForPackage(TemaManager.class);

    private static final String CLAVE_TEMA = "tema";

    private TemaManager() {
    }

    public static String obtenerTema() {
        return PREFS.get(CLAVE_TEMA, "claro");
    }

    public static void guardarTema(String tema) {
        PREFS.put(CLAVE_TEMA, tema);
    }
}
