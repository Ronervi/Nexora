package com.estadisticas.ui;

import com.estadisticas.model.*;
import com.estadisticas.repo.ImportacionRepo;
import com.estadisticas.service.ConjuntoService;
import com.estadisticas.service.ImportService;
import com.estadisticas.service.ImportService.*;
import com.estadisticas.util.Conversor;
import javafx.beans.property.SimpleStringProperty;
import javafx.geometry.Insets;
import javafx.scene.control.*;
import javafx.scene.layout.*;
import javafx.stage.FileChooser;

import java.nio.file.Path;
import java.text.Normalizer;
import java.util.*;

/** Importacion de CSV/Excel: seleccion de hoja, mapeo de columnas, vista previa y confirmacion (RF-04). */
public final class ImportView extends BorderPane {
    private final Ui.SelectorConjunto selector = new Ui.SelectorConjunto(false);
    private final Label archivoLbl = new Label("(ningun archivo)");
    private final ComboBox<String> hojas = new ComboBox<>();
    private final ComboBox<Politica> politica = new ComboBox<>();
    private final GridPane mapeoGrid = new GridPane();
    private final TableView<List<String>> previaTabla = new TableView<>();
    private final ListView<String> errores = new ListView<>();
    private final Label resumen = new Label();
    private final TableView<ImportacionRepo.Entrada> historial = new TableView<>();
    private final Button btnConfirmar = new Button("Confirmar importacion");
    private final Button btnCancelar = new Button("Cancelar");

    private Path archivo;
    private Tabla tabla;
    private List<Campo> campos = List.of();
    private final List<ComboBox<Campo>> combos = new ArrayList<>();
    private Previa previa;

    public ImportView() {
        setPadding(new Insets(8));
        boolean puede = Sesion.puede(Permiso.IMPORTAR);
        Button elegir = Ui.boton("Elegir archivo...", this::elegirArchivo);
        Button verPrevia = Ui.boton("Vista previa", this::previsualizar);
        elegir.setDisable(!puede); verPrevia.setDisable(!puede);
        politica.getItems().addAll(Politica.values());
        politica.setValue(Politica.OMITIR_ERRONEAS);
        hojas.setPromptText("Hoja");
        hojas.setOnAction(e -> { if (archivo != null && hojas.getValue() != null) Ui.intentar(this::leerArchivo); });
        btnConfirmar.setDisable(true); btnCancelar.setDisable(true);
        btnConfirmar.setOnAction(e -> Ui.intentar(this::confirmar));
        btnCancelar.setOnAction(e -> Ui.intentar(this::cancelar));
        selector.setOnAction(e -> { limpiar(); recargarHistorial(); if (tabla != null) construirMapeo(); });

        VBox arriba = new VBox(6, Ui.fila(new Label("Conjunto destino:"), selector, elegir, archivoLbl, hojas),
                new Label("Asocie cada columna del archivo con un campo del conjunto:"), mapeoGrid,
                Ui.fila(new Label("Politica ante errores:"), politica, verPrevia, btnConfirmar, btnCancelar), resumen);
        setTop(arriba);

        previaTabla.setPlaceholder(new Label("Sin vista previa."));
        errores.setPlaceholder(new Label("Sin errores."));
        SplitPane centro = new SplitPane(new VBox(4, new Label("Registros validos (primeros 50)"), previaTabla),
                new VBox(4, new Label("Filas rechazadas y motivo"), errores));
        VBox.setVgrow(previaTabla, Priority.ALWAYS);
        VBox.setVgrow(errores, Priority.ALWAYS);
        centro.setDividerPositions(0.6);

        TableColumn<ImportacionRepo.Entrada, String> a = col("Fecha", e -> e.inicio());
        TableColumn<ImportacionRepo.Entrada, String> b = col("Archivo", e -> e.archivo());
        TableColumn<ImportacionRepo.Entrada, String> c = col("Estado", e -> e.estado());
        TableColumn<ImportacionRepo.Entrada, String> d = col("Leidas", e -> String.valueOf(e.leidas()));
        TableColumn<ImportacionRepo.Entrada, String> f = col("Importadas", e -> String.valueOf(e.importadas()));
        TableColumn<ImportacionRepo.Entrada, String> g = col("Rechazadas", e -> String.valueOf(e.rechazadas()));
        historial.getColumns().addAll(a, b, c, d, f, g);
        historial.setPrefHeight(150);
        historial.setPlaceholder(new Label("Sin importaciones previas."));
        historial.setOnMouseClicked(ev -> {
            ImportacionRepo.Entrada en = historial.getSelectionModel().getSelectedItem();
            if (ev.getClickCount() == 2 && en != null && en.detalle() != null) {
                TextArea ta = new TextArea(en.detalle());
                ta.setEditable(false);
                ta.setPrefSize(600, 300);
                Dialog<Void> dlg = new Dialog<>();
                dlg.setTitle("Detalle de errores");
                dlg.getDialogPane().setContent(ta);
                dlg.getDialogPane().getButtonTypes().add(ButtonType.CLOSE);
                dlg.showAndWait();
            }
        });
        setCenter(centro);
        setBottom(new VBox(4, new Label("Historial de importaciones (doble clic para ver errores)"), historial));
    }

    public void refrescar() { Ui.intentar(() -> { selector.refrescar(); recargarHistorial(); }); }

    private static <T> TableColumn<T, String> col(String t, java.util.function.Function<T, String> fn) {
        TableColumn<T, String> c = new TableColumn<>(t);
        c.setCellValueFactory(x -> new SimpleStringProperty(fn.apply(x.getValue())));
        return c;
    }

    private void elegirArchivo() {
        FileChooser fc = new FileChooser();
        fc.getExtensionFilters().add(new FileChooser.ExtensionFilter("CSV y Excel", "*.csv", "*.txt", "*.xlsx", "*.xls", "*.xlsm"));
        java.io.File f = fc.showOpenDialog(getScene().getWindow());
        if (f == null) return;
        archivo = f.toPath();
        archivoLbl.setText(f.getName());
        hojas.getItems().setAll(ImportService.hojas(archivo));
        hojas.setDisable(hojas.getItems().isEmpty());
        if (!hojas.getItems().isEmpty()) hojas.getSelectionModel().selectFirst(); // dispara la lectura
        else leerArchivo();
    }

    private void leerArchivo() {
        Path ar = archivo;
        String hoja = hojas.getValue();
        Ui.segundoPlano(() -> ImportService.leer(ar, hoja), t -> {
            tabla = t;
            limpiar();
            construirMapeo();
            resumen.setText("Archivo leido: " + t.filas().size() + " fila(s) y " + t.encabezados().size() + " columna(s).");
        });
    }

    private void construirMapeo() {
        mapeoGrid.getChildren().clear();
        combos.clear();
        if (selector.getValue() == null || tabla == null) return;
        campos = ConjuntoService.campos(selector.getValue().id(), true);
        mapeoGrid.setHgap(8); mapeoGrid.setVgap(4);
        for (int i = 0; i < tabla.encabezados().size(); i++) {
            ComboBox<Campo> cb = new ComboBox<>();
            cb.getItems().add(null);
            cb.getItems().addAll(campos);
            cb.setPromptText("(ignorar)");
            cb.setConverter(new javafx.util.StringConverter<>() {
                @Override public String toString(Campo c) { return c == null ? "(ignorar)" : c.nombre(); }
                @Override public Campo fromString(String s) { return null; }
            });
            String enc = normalizar(tabla.encabezados().get(i));
            campos.stream().filter(c -> normalizar(c.nombre()).equals(enc) || c.clave().equals(enc)).findFirst().ifPresent(cb::setValue);
            combos.add(cb);
            mapeoGrid.add(new Label(tabla.encabezados().get(i) + "  ->"), (i % 3) * 2, i / 3);
            mapeoGrid.add(cb, (i % 3) * 2 + 1, i / 3);
        }
    }

    private static String normalizar(String s) {
        return Normalizer.normalize(s == null ? "" : s.trim(), Normalizer.Form.NFD).replaceAll("\\p{M}", "")
                .toLowerCase().replaceAll("[^a-z0-9]+", "_").replaceAll("^_+|_+$", "");
    }

    private void previsualizar() {
        if (tabla == null || selector.getValue() == null) { Ui.error("Elija un conjunto y un archivo primero."); return; }
        Map<Integer, Campo> mapeo = new LinkedHashMap<>();
        for (int i = 0; i < combos.size(); i++) if (combos.get(i).getValue() != null) mapeo.put(i, combos.get(i).getValue());
        if (mapeo.isEmpty()) { Ui.error("Asocie al menos una columna con un campo."); return; }
        long idCj = selector.getValue().id();
        Politica pol = politica.getValue();
        Ui.segundoPlano(() -> ImportService.previsualizar(idCj, tabla, mapeo, pol), p -> {
            previa = p;
            mostrarPrevia();
        });
    }

    private void mostrarPrevia() {
        previaTabla.getColumns().clear();
        List<Campo> usados = new ArrayList<>();
        if (!previa.validas().isEmpty()) usados.addAll(previa.validas().get(0).keySet());
        for (int i = 0; i < usados.size(); i++) {
            final Campo c = usados.get(i);
            previaTabla.getColumns().add(ImportView.<List<String>>col(c.nombre(), fila -> fila.get(campoIdx(usados, c))));
        }
        List<List<String>> filas = new ArrayList<>();
        for (Map<Campo, Object> v : previa.validas().subList(0, Math.min(50, previa.validas().size()))) {
            List<String> f = new ArrayList<>();
            for (Campo c : usados) f.add(Conversor.mostrar(c.tipo(), v.get(c)));
            filas.add(f);
        }
        previaTabla.getItems().setAll(filas);
        errores.getItems().setAll(previa.errores().stream().map(e -> "Fila " + e.fila() + ": " + e.motivo()).toList());
        resumen.setText("Leidas: " + previa.leidas() + " | Validas: " + previa.validas().size()
                + " | Con errores: " + previa.errores().size() + (previa.vacias() > 0 ? " | Vacias ignoradas: " + previa.vacias() : "")
                + ". Revise y confirme; nada se guarda hasta confirmar.");
        btnConfirmar.setDisable(previa.validas().isEmpty() && previa.errores().isEmpty());
        btnCancelar.setDisable(false);
    }

    private static int campoIdx(List<Campo> l, Campo c) { return l.indexOf(c); }

    private void confirmar() {
        if (previa == null) return;
        Previa p = previa;
        String nombre = archivo.getFileName().toString();
        String formato = ImportService.formato(archivo);
        btnConfirmar.setDisable(true);
        Ui.segundoPlano(() -> {
            try { return ImportService.confirmar(p, nombre, formato); }
            catch (RuntimeException e) { javafx.application.Platform.runLater(() -> btnConfirmar.setDisable(false)); throw e; }
        }, r -> {
            Ui.info(r.mensaje());
            limpiar();
            recargarHistorial();
        });
    }

    private void cancelar() {
        if (previa != null) ImportService.cancelar(previa, archivo.getFileName().toString(), ImportService.formato(archivo));
        limpiar();
        resumen.setText("Importacion cancelada: no se incorporo ningun registro.");
        recargarHistorial();
    }

    private void limpiar() {
        previa = null;
        previaTabla.getColumns().clear();
        previaTabla.getItems().clear();
        errores.getItems().clear();
        btnConfirmar.setDisable(true);
        btnCancelar.setDisable(true);
    }

    private void recargarHistorial() {
        if (selector.getValue() == null) { historial.getItems().clear(); return; }
        historial.getItems().setAll(ImportService.historial(selector.getValue().id()));
    }
}

