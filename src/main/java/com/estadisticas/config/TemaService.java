package com.estadisticas.config;

import javafx.scene.Scene;

public final class TemaService {
    
    private TemaService() {
    }

    public static void aplicarTema(Scene escena) {
        if (escena == null || escena.getRoot() == null) {
            return;
        }

        String tema = TemaManager.obtenerTema();

        escena.getRoot().getStyleClass().remove("tema-oscuro");

        if ("oscuro".equals(tema)) {
            escena.getRoot().getStyleClass().add("tema-oscuro");
        }
    }

    public static void cambiarTema(Scene escena) {
        if (escena == null || escena.getRoot() == null) {
            return;
        }

        boolean esOscuro = escena.getRoot()
        .getStyleClass()
        .contains("tema-oscuro");

        escena.getRoot().getStyleClass().remove("tema-oscuro");

        String nuevoTema;

        if (esOscuro) {
            nuevoTema = "claro";
        } else {
            nuevoTema = "oscuro";
            escena.getRoot().getStyleClass().add("tema-oscuro");
        }

        TemaManager.guardarTema(nuevoTema);
    }

    public static boolean esTemaOscuro() {
        return "oscuro".equals(TemaManager.obtenerTema());
    }
}
