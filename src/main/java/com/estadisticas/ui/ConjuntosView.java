package com.estadisticas.ui;

import com.estadisticas.model.*;
import com.estadisticas.service.ConjuntoService;
import javafx.beans.property.SimpleStringProperty;
import javafx.geometry.Insets;
import javafx.scene.control.*;
import javafx.scene.layout.*;

import java.util.Optional;

/** Administracion de conjuntos de datos y campos (RF-02.02, RF-02.03, RF-03.06). */
public final class ConjuntosView extends BorderPane {
    private final ListView<Conjunto> lista = new ListView<>();
    private final TableView<Campo> tabla = new TableView<>();
    private final Button btnArchivar = new Button("Archivar / restaurar");

    public ConjuntosView() {
        setPadding(new Insets(8));
        getStyleClass().add("conjuntos-view");
lista.getStyleClass().add("conjuntos-lista");
tabla.getStyleClass().add("conjuntos-tabla");
        boolean admin = Sesion.puede(Permiso.GESTIONAR_CONJUNTOS);

        Button nuevo = Ui.boton("Nuevo conjunto", this::nuevo);
        Button editar = Ui.boton("Editar", this::editar);
        btnArchivar.setOnAction(e -> Ui.intentar(this::archivar));
        Label tituloConjuntos = new Label("Conjuntos de datos");
tituloConjuntos.getStyleClass().add("seccion-titulo");

HBox accionesConjuntos = Ui.fila(nuevo, editar);
accionesConjuntos.getStyleClass().add("conjuntos-acciones");

VBox izq = new VBox(
        12,
        tituloConjuntos,
        lista,
        accionesConjuntos,
        btnArchivar
);

izq.getStyleClass().add("conjuntos-panel");
izq.setPadding(new Insets(16));
izq.setPrefWidth(300);
        izq.setPrefWidth(280);
        VBox.setVgrow(lista, Priority.ALWAYS);

        TableColumn<Campo, String> cNom = new TableColumn<>("Campo");
        cNom.setCellValueFactory(c -> new SimpleStringProperty(c.getValue().nombre()));
        TableColumn<Campo, String> cTipo = new TableColumn<>("Tipo");
        cTipo.setCellValueFactory(c -> new SimpleStringProperty(c.getValue().tipo().name()));
        TableColumn<Campo, String> cObl = new TableColumn<>("Obligatorio");
        cObl.setCellValueFactory(c -> new SimpleStringProperty(c.getValue().obligatorio() ? "Si" : "No"));
        TableColumn<Campo, String> cUni = new TableColumn<>("Unico");
        cUni.setCellValueFactory(c -> new SimpleStringProperty(c.getValue().unico() ? "Si" : "No"));
        TableColumn<Campo, String> cAct = new TableColumn<>("Estado");
        cAct.setCellValueFactory(c -> new SimpleStringProperty(c.getValue().activo() ? "Activo" : "Inactivo"));
        tabla.getColumns().addAll(cNom, cTipo, cObl, cUni, cAct);
        tabla.setColumnResizePolicy(TableView.CONSTRAINED_RESIZE_POLICY_FLEX_LAST_COLUMN);

        Button nCampo = Ui.boton("Agregar campo", () -> dialogoCampo(null));
        Button eCampo = Ui.boton("Editar campo", () -> {
            Campo c = tabla.getSelectionModel().getSelectedItem();
            if (c != null) dialogoCampo(c);
        });
        Label tituloCampos = new Label("Campos del conjunto seleccionado");
tituloCampos.getStyleClass().add("seccion-titulo");

HBox accionesCampos = Ui.fila(nCampo, eCampo);
accionesCampos.getStyleClass().add("conjuntos-acciones");

VBox der = new VBox(
        12,
        tituloCampos,
        tabla,
        accionesCampos
);

der.getStyleClass().add("conjuntos-panel");
der.setPadding(new Insets(16));
        VBox.setVgrow(tabla, Priority.ALWAYS);

        for (Button b : new Button[]{nuevo, editar, btnArchivar, nCampo, eCampo}) b.setDisable(!admin);
        setLeft(izq);
        setCenter(der);
        BorderPane.setMargin(der, new Insets(0, 0, 0, 8));
        lista.getSelectionModel().selectedItemProperty().addListener((o, a, b) -> cargarCampos());
        refrescar();
    }

    public void refrescar() {
        Conjunto sel = lista.getSelectionModel().getSelectedItem();
        lista.getItems().setAll(ConjuntoService.listar(true));
        if (sel != null) lista.getItems().stream().filter(c -> c.id() == sel.id()).findFirst()
            .ifPresent(c -> lista.getSelectionModel().select(c));
        else if (!lista.getItems().isEmpty()) lista.getSelectionModel().selectFirst();
    }

    private void cargarCampos() {
        Conjunto c = lista.getSelectionModel().getSelectedItem();
        if (c == null) tabla.getItems().clear();
        else tabla.getItems().setAll(ConjuntoService.campos(c.id(), false));
    }

    private void nuevo() {
        Optional<String[]> r = pedirConjunto(null);
        r.ifPresent(v -> { ConjuntoService.crear(v[0], v[1]); refrescar(); });
    }

    private void editar() {
        Conjunto c = lista.getSelectionModel().getSelectedItem();
        if (c == null) return;
        pedirConjunto(c).ifPresent(v -> { ConjuntoService.actualizar(c.id(), v[0], v[1]); refrescar(); });
    }

    private void archivar() {
        Conjunto c = lista.getSelectionModel().getSelectedItem();
        if (c == null) return;
        String msg = c.archivado() ? "Restaurar el conjunto '" + c.nombre() + "'?"
        : "Archivar el conjunto '" + c.nombre() + "'? Los datos se conservan pero no admitiran cambios.";
        if (Ui.confirmar(msg)) { ConjuntoService.archivar(c.id(), !c.archivado()); refrescar(); }
    }

    private Optional<String[]> pedirConjunto(Conjunto c) {
        Dialog<String[]> d = new Dialog<>();
        d.setTitle(c == null ? "Nuevo conjunto" : "Editar conjunto");
        TextField nombre = new TextField(c == null ? "" : c.nombre());
        TextArea desc = new TextArea(c == null || c.descripcion() == null ? "" : c.descripcion());
        desc.setPrefRowCount(3);
        GridPane g = new GridPane();
        g.setHgap(8); g.setVgap(8); g.setPadding(new Insets(12));
        g.addRow(0, new Label("Nombre:"), nombre);
        g.addRow(1, new Label("Descripcion:"), desc);
        d.getDialogPane().setContent(g);
        d.getDialogPane().getButtonTypes().addAll(ButtonType.OK, ButtonType.CANCEL);
        d.setResultConverter(b -> b == ButtonType.OK ? new String []{nombre.getText(), desc.getText()} : null);
        return d.showAndWait();
    }

    private void dialogoCampo(Campo existente) {
        Conjunto cj = lista.getSelectionModel().getSelectedItem();
        if (cj == null) return;
        Dialog<ButtonType> d = new Dialog<>();
        d.setTitle(existente == null ? "Nuevo campo" : "Editar campo");
        TextField nombre = new TextField(existente == null ? "" : existente.nombre());
        ComboBox<TipoDato> tipo = new ComboBox<>();
        tipo.getItems().addAll(TipoDato.values());
        tipo.setValue(existente == null ? TipoDato.TEXTO : existente.tipo());
        CheckBox obl = new CheckBox("Obligatorio");
        obl.setSelected(existente != null && existente.obligatorio());
        CheckBox uni = new CheckBox("Valor unico");
        uni.setSelected(existente != null && existente.unico());
        CheckBox act = new CheckBox("Activo");
        act.setSelected(existente == null || existente.activo());
        GridPane g = new GridPane();
        g.setHgap(8); g.setVgap(8); g.setPadding(new Insets(12));
        g.addRow(0, new Label("Nombre:"), nombre);
        g.addRow(1, new Label("Tipo:"), tipo);
        g.addRow(2, new Label(""), obl);
        g.addRow(3, new Label(""), uni);
        if (existente != null) g.addRow(4, new Label(""), act);
        d.getDialogPane().setContent(g);
        d.getDialogPane().getButtonTypes().addAll(ButtonType.OK, ButtonType.CANCEL);
        d.getDialogPane().lookupButton(ButtonType.OK).addEventFilter(javafx.event.ActionEvent.ACTION, ev -> {
            try {
                if (existente == null) ConjuntoService.crearCampo(cj.id(), nombre.getText(), tipo.getValue(), obl.isSelected(), uni.isSelected());
                else ConjuntoService.actualizarCampo(existente, nombre.getText(), tipo.getValue(), obl.isSelected(), uni.isSelected(), act.isSelected());
            } catch (RuntimeException ex) { ev.consume(); Ui.error(Ui.mensaje(ex));}
        });
        if (d.showAndWait().filter(b -> b == ButtonType.OK).isPresent()) cargarCampos(); 
    }
    
}
