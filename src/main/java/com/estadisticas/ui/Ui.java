package com.estadisticas.ui;

import com.estadisticas.model.Conjunto;
import com.estadisticas.service.ConjuntoService;
import com.estadisticas.util.AppException;
import javafx.application.Platform;
import javafx.concurrent.Task;
import javafx.scene.control.*;
import javafx.scene.layout.HBox;
import javafx.geometry.Insets;
import javafx.geometry.Pos;

import java.io.PrintWriter;
import java.io.StringWriter;
import java.nio.file.Paths;
import java.util.List;
import java.util.concurrent.Executors;
import java.util.concurrent.ExecutorService;
import java.util.function.Consumer;
import java.util.function.Supplier;

/** Utilidades de interfaz: mensajes, tareas en segundo plano y selector de conjunto. */
public final class Ui {
    private static final ExecutorService HILOS = Executors.newCachedThreadPool(r -> {
        Thread t = new Thread(r, "tarea-bg");
        t.setDaemon(true);
        return t;
    });

    private Ui() {}

    public static void error(String msg) {
        Alert a = new Alert(Alert.AlertType.ERROR, msg, ButtonType.OK);
        a.setHeaderText("No se pudo completar la operacion");
        a.showAndWait();
    }

    public static void info(String msg) {
        Alert a = new Alert(Alert.AlertType.INFORMATION, msg, ButtonType.OK);
        a.setHeaderText(null);
        a.showAndWait();
    }

    public static boolean confirmar(String msg) {
        Alert a = new Alert(Alert.AlertType.CONFIRMATION, msg, ButtonType.YES, ButtonType.NO);
        a.setHeaderText(null);
        return a.showAndWait().filter(b -> b == ButtonType.YES).isPresent();
    }

    public static String mensaje(Throwable t) {
        return t instanceof AppException ? t.getMessage() : "Error inesperado: " + t;
    }

    /** Ejecuta una accion y muestra el error si falla. */
    public static void intentar(Runnable r) {
        try { r.run(); } catch (RuntimeException e) { error(mensaje(e)); }
    }

    /** Ejecuta trabajo pesado fuera del hilo de la interfaz para no bloquearla (RNF-02). */
   public static <T> void segundoPlano(Supplier<T> trabajo, Consumer<T> alTerminar) {
    Task<T> t = new Task<>() {
        @Override
        protected T call() {
            return trabajo.get();
        }
    };

    t.setOnSucceeded(e -> alTerminar.accept(t.getValue()));

    t.setOnFailed(e -> {
        t.getException().printStackTrace();
        error(mensaje(t.getException()));
    });

    HILOS.submit(t);
}

    public static Button boton(String texto, Runnable accion) {
        Button b = new Button(texto);
        b.setOnAction(e -> intentar(accion));
        return b;
    }

    public static HBox fila(javafx.scene.Node... nodos) {
        HBox h = new HBox(8, nodos);
        h.setAlignment(Pos.CENTER_LEFT);
        h.setPadding(new Insets(4));
        return h;
    }

    /** ComboBox de conjuntos de datos que se puede refrescar. */
    public static final class SelectorConjunto extends ComboBox<Conjunto> {
        private final boolean incluirArchivados;

        public SelectorConjunto(boolean incluirArchivados) {
            this.incluirArchivados = incluirArchivados;
            setPromptText("Conjunto de datos");
            setPrefWidth(260);
        }

        public void refrescar() {
            Long prev = getValue() == null ? null : getValue().id();
            List<Conjunto> l = ConjuntoService.listar(incluirArchivados);
            getItems().setAll(l);
            if (prev != null) l.stream().filter(c -> c.id() == prev).findFirst().ifPresent(this::setValue);
            if (getValue() == null && !l.isEmpty()) setValue(l.get(0));
        }
    }
}
