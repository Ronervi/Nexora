package com.estadisticas.ui;

import com.estadisticas.model.*;
import com.estadisticas.service.ConjuntoService;
import com.estadisticas.service.RegistroService;
import com.estadisticas.util.Conversor;
import javafx.beans.property.ReadOnlyObjectWrapper;
import javafx.collections.FXCollections;
import javafx.collections.ObservableList;
import javafx.collections.transformation.FilteredList;
import javafx.collections.transformation.SortedList;
import javafx.geometry.Insets;
import javafx.scene.control.*;
import javafx.scene.layout.*;

import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.*;

/** Carga, consulta, edicion y eliminacion de registros con busqueda, orden y filtro (RF-03). */
public final class RegistrosView extends BorderPane {
    private final Ui.SelectorConjunto selector = new Ui.SelectorConjunto(true);
    private final TableView<Fila> tabla = new TableView<>();
    private final ObservableList<Fila> datos = FXCollections.observableArrayList();
    private final TextField buscar = new TextField();
    private final Label contador = new Label();
    private final FilteredList<Fila> filtrada = new FilteredList<>(datos, f -> true);
    private List<Campo> campos = List.of();

    public RegistrosView() {
        setPadding(new Insets(8));
        getStyleClass().add("registros-view");
tabla.getStyleClass().add("registros-tabla");
buscar.getStyleClass().add("registros-buscador");
contador.getStyleClass().add("registros-contador");
        boolean escribe = Sesion.puede(Permiso.ESCRIBIR_REGISTROS);
        buscar.setPromptText("Buscar en todos los campos...");
        buscar.setPrefWidth(280);
        Button nuevo = Ui.boton("Nuevo registro", () -> formulario(null));
        Button editar = Ui.boton("Editar", () -> { Fila f = tabla.getSelectionModel().getSelectedItem(); if (f != null) formulario(f); });
        Button borrar = Ui.boton("Eliminar", this::eliminar);
        for (Button b : new Button[]{nuevo, editar, borrar}) b.setDisable(!escribe);
        VBox barraSuperior = new VBox(
        12,
        Ui.fila(
                new Label("Conjunto:"),
                selector,
                buscar,
                contador
        ),
        Ui.fila(nuevo, editar, borrar)
);

barraSuperior.getStyleClass().add("registros-toolbar");
barraSuperior.setPadding(new Insets(12));

setTop(barraSuperior);
        setCenter(tabla);
        tabla.setPlaceholder(new Label("No hay registros para mostrar."));
        SortedList<Fila> ordenada = new SortedList<>(filtrada);
        ordenada.comparatorProperty().bind(tabla.comparatorProperty());
        tabla.setItems(ordenada);
        buscar.textProperty().addListener((o, a, b) -> filtrada.setPredicate(f -> coincide(f, b)));
        selector.setOnAction(e -> cargar());
        tabla.setOnMouseClicked(e -> { if (e.getClickCount() == 2 && escribe) editar.fire(); });
    }

    public void refrescar() { Ui.intentar(() -> { selector.refrescar(); cargar(); }); }

    private void cargar() {
        Conjunto cj = selector.getValue();
        tabla.getColumns().clear();
        datos.clear();
        if (cj == null) return;
        campos = ConjuntoService.campos(cj.id(), true);
        for (Campo c : campos) {
            TableColumn<Fila, Object> col = new TableColumn<>(c.nombre());
            col.setCellValueFactory(f -> new ReadOnlyObjectWrapper<>(f.getValue().valor(c.id())));
            col.setCellFactory(tc -> new TableCell<>() {
                @Override protected void updateItem(Object v, boolean vacio) {
                    super.updateItem(v, vacio);
                    setText(vacio || v == null ? null : Conversor.mostrar(c.tipo(), v));
                }
            });
            tabla.getColumns().add(col);
        }
        TableColumn<Fila, String> creado = new TableColumn<>("Creado");
        creado.setCellValueFactory(f -> new ReadOnlyObjectWrapper<>(f.getValue().creadoEn()));
        tabla.getColumns().add(creado);

        TableColumn<Fila, String> mod = new TableColumn<>("Modificado");
        mod.setCellValueFactory(f -> new ReadOnlyObjectWrapper<>(f.getValue().actualizadoEn()));
        tabla.getColumns().add(mod);
        Ui.segundoPlano(() -> RegistroService.listar(cj.id()), lista -> {
            buscar.clear();
            datos.setAll(lista);
            contador.setText(lista.size() + " registro(s)");
        });
    }

    private boolean coincide(Fila f, String texto) {
        if (texto == null || texto.isBlank()) return true;
        String t = texto.toLowerCase();
        for (Campo c : campos) {
            Object v = f.valor(c.id());
            if (v != null && Conversor.mostrar(c.tipo(), v).toLowerCase().contains(t)) return true;
        }
        return false;
    }

    private void eliminar() {
        Fila f = tabla.getSelectionModel().getSelectedItem();
        if (f == null || selector.getValue() == null) return;
        if (Ui.confirmar("Eliminar el registro seleccionado? Esta accion no se puede deshacer.")) {
            RegistroService.eliminar(selector.getValue().id(), f.id());
            cargar();
        }
    }

    private void formulario(Fila existente) {
        Conjunto cj = selector.getValue();
        if (cj == null) return;
        if (cj.archivado()) { Ui.error("El conjunto esta archivado y no admite cambios."); return; }
        if (campos.isEmpty()) { Ui.error("El conjunto no tiene campos activos. Defina campos primero."); return; }
        Dialog<ButtonType> d = new Dialog<>();
        d.setTitle(existente == null ? "Nuevo registro" : "Editar registro");
        GridPane g = new GridPane();
        g.setHgap(8); g.setVgap(8); g.setPadding(new Insets(12));
        Map<Long, javafx.scene.Node> ctrl = new LinkedHashMap<>();
        int fila = 0;
        for (Campo c : campos) {
            Object v = existente == null ? null : existente.valor(c.id());
            javafx.scene.Node n;
            switch (c.tipo()) {
                case FECHA -> {
                    DatePicker dp = new DatePicker((LocalDate) v);
                    dp.setConverter(new javafx.util.StringConverter<>() {
                        final DateTimeFormatter fmt = DateTimeFormatter.ofPattern(com.estadisticas.config.Config.formatoFecha());
                        @Override public String toString(LocalDate x) { return x == null ? "" : x.format(fmt); }
                        @Override public LocalDate fromString(String s) {
                            try { return s == null || s.isBlank() ? null : LocalDate.parse(s.trim(), fmt); }
                            catch (RuntimeException e) { return null; }
                        }
                    });
                    n = dp;
                }
                case BOOLEANO -> {
                    CheckBox cb = new CheckBox();
                    cb.setAllowIndeterminate(true);
                    if (v == null) cb.setIndeterminate(true); else cb.setSelected((Boolean) v);
                    n = cb;
                }
                default -> n = new TextField(v == null ? "" : Conversor.mostrar(c.tipo(), v));
            }
            ctrl.put(c.id(), n);
            g.addRow(fila++, new Label(c.nombre() + (c.obligatorio() ? " *" : "") + ":"), n);
        }
        ScrollPane sp = new ScrollPane(g);
        sp.setFitToWidth(true);
        sp.setPrefViewportHeight(Math.min(420, 48 * campos.size() + 30));
        d.getDialogPane().setContent(sp);
        d.getDialogPane().getButtonTypes().addAll(ButtonType.OK, ButtonType.CANCEL);
        d.getDialogPane().lookupButton(ButtonType.OK).addEventFilter(javafx.event.ActionEvent.ACTION, ev -> {
            try {
                Map<Long, String> textos = new HashMap<>();
                for (Campo c : campos) {
                    javafx.scene.Node n = ctrl.get(c.id());
                    String s;
                    if (n instanceof DatePicker dp) {
                        String escrito = dp.getEditor().getText();
                        if (dp.getValue() == null && escrito != null && !escrito.isBlank())
                            throw new com.estadisticas.util.AppException(c.nombre() + ": fecha invalida (formato "
                                    + com.estadisticas.config.Config.formatoFecha() + ").");
                        s = dp.getValue() == null ? "" : dp.getValue().toString();
                    } else if (n instanceof CheckBox cb) s = cb.isIndeterminate() ? "" : (cb.isSelected() ? "si" : "no");
                    else s = ((TextField) n).getText();
                    textos.put(c.id(), s);
                }
                if (existente == null) RegistroService.crear(cj.id(), textos);
                else RegistroService.actualizar(cj.id(), existente.id(), textos);
            } catch (RuntimeException ex) { ev.consume(); Ui.error(Ui.mensaje(ex)); }
        });
        if (d.showAndWait().filter(b -> b == ButtonType.OK).isPresent()) cargar();
    }
}
