package com.estadisticas.ui;

import com.estadisticas.db.Db;
import com.estadisticas.model.*;
import com.estadisticas.repo.AnalisisRepo;
import com.estadisticas.service.*;
import com.estadisticas.service.EstadisticaService.*;
import com.estadisticas.service.ExportService.Formato;
import com.estadisticas.util.AppException;
import com.estadisticas.util.Conversor;
import com.google.gson.Gson;
import com.google.gson.reflect.TypeToken;
import javafx.beans.property.SimpleStringProperty;
import javafx.collections.FXCollections;
import javafx.geometry.Insets;
import javafx.scene.chart.*;
import javafx.scene.control.*;
import javafx.scene.layout.*;
import javafx.stage.FileChooser;

import java.nio.file.Path;
import java.util.*;
import java.util.stream.Collectors;

/** Indicadores, graficos, tablas, filtros, analisis guardados y exportacion (RF-06, RF-07, RF-08). */
public final class DashboardView extends BorderPane {
    private static final Gson GSON = new Gson();

    private record Guardado(Long idMedida, Long idGrupo, String periodo, String funcion) {}

    private final Ui.SelectorConjunto selector = new Ui.SelectorConjunto(true);
    private final ComboBox<Campo> medida = new ComboBox<>();
    private final ComboBox<Campo> grupo = new ComboBox<>();
    private final ComboBox<Funcion> funcion = new ComboBox<>();
    private final ComboBox<Periodo> periodo = new ComboBox<>();
    private final VBox filtrosBox = new VBox(4);
    private final FlowPane kpis = new FlowPane(10, 10);
    private final StackPane graficoBox = new StackPane();
    private final ToggleButton tglLineas = new ToggleButton("Ver como lineas");
    private final TableView<Grupo> tabla = new TableView<>();
    private final Label avisos = new Label();
    private final ComboBox<AnalisisRepo.Entrada> guardados = new ComboBox<>();

    private List<Campo> campos = List.of();
    private Analisis ultimo;
    private Parametros ultimosParametros;

    public DashboardView() {
        setPadding(new Insets(8));
        medida.setPromptText("Medida (campo numerico)");
        grupo.setPromptText("Agrupar por");
        funcion.getItems().addAll(Funcion.values());
        funcion.setValue(Funcion.SUMA);
        periodo.getItems().addAll(Periodo.values());
        periodo.setValue(Periodo.MES);
        conversor(medida, "(solo contar registros)");
        conversor(grupo, "(sin agrupar)");

        Button calcular = Ui.boton("Calcular", this::calcular);
        Button addFiltro = Ui.boton("+ Filtro", () -> filtrosBox.getChildren().add(new FiltroRow()));
        Button guardar = Ui.boton("Guardar analisis", this::guardar);
        Button cargarG = Ui.boton("Cargar", this::cargarGuardado);
        Button borrarG = Ui.boton("Eliminar", this::borrarGuardado);
        guardar.setDisable(!Sesion.puede(Permiso.GESTIONAR_ANALISIS));
        borrarG.setDisable(!Sesion.puede(Permiso.GESTIONAR_ANALISIS));
        guardados.setPromptText("Analisis guardados");
        Button eCsv = Ui.boton("CSV", () -> exportar(Formato.CSV));
        Button eXls = Ui.boton("Excel", () -> exportar(Formato.XLSX));
        Button ePdf = Ui.boton("PDF", () -> exportar(Formato.PDF));
        boolean exp = Sesion.puede(Permiso.EXPORTAR);
        eCsv.setDisable(!exp); eXls.setDisable(!exp); ePdf.setDisable(!exp);

        VBox controles = new VBox(4,
                Ui.fila(new Label("Conjunto:"), selector, new Label("Medida:"), medida, new Label("Funcion:"), funcion),
                Ui.fila(new Label("Agrupar por:"), grupo, new Label("Periodo (fechas):"), periodo, addFiltro, calcular),
                filtrosBox,
                Ui.fila(guardados, cargarG, guardar, borrarG, new Label("  Exportar:"), eCsv, eXls, ePdf));
        setTop(controles);

        tglLineas.getStyleClass().add("boton-secundario");
        tglLineas.setOnAction(e -> dibujarGrafico());
        configurarTabla();
        VBox centro = new VBox(8, kpis, Ui.fila(tglLineas), graficoBox, avisos, new Label("Detalle (doble clic para ver los registros de origen)"), tabla);
        graficoBox.setPrefHeight(280);
        VBox.setVgrow(tabla, Priority.ALWAYS);
        setCenter(centro);
        selector.setOnAction(e -> Ui.intentar(this::cambioConjunto));
    }

    public void refrescar() { Ui.intentar(() -> { selector.refrescar(); cambioConjunto(); }); }

    private static void conversor(ComboBox<Campo> cb, String vacio) {
        cb.setConverter(new javafx.util.StringConverter<>() {
            @Override public String toString(Campo c) { return c == null ? vacio : c.nombre(); }
            @Override public Campo fromString(String s) { return null; }
        });
    }

    private void cambioConjunto() {
        Conjunto cj = selector.getValue();
        filtrosBox.getChildren().clear();
        campos = cj == null ? List.of() : ConjuntoService.campos(cj.id(), true);
        medida.getItems().setAll(); medida.getItems().add(null);
        medida.getItems().addAll(campos.stream().filter(c -> c.tipo().esNumerico()).toList());
        grupo.getItems().setAll(); grupo.getItems().add(null);
        grupo.getItems().addAll(campos);
        medida.setValue(null); grupo.setValue(null);
        if (cj == null) guardados.getItems().clear();
        else cambioConjuntoSinReset(cj.id());
    }

    private void configurarTabla() {
        tabla.getColumns().add(col("Grupo", g -> g.etiqueta()));
        tabla.getColumns().add(col("Registros", g -> String.valueOf(g.resumen().registros())));
        tabla.getColumns().add(col("Validos", g -> String.valueOf(g.resumen().validos())));
        tabla.getColumns().add(col("Suma", g -> num(g.resumen().validos() == 0 ? null : g.resumen().suma())));
        tabla.getColumns().add(col("Promedio", g -> num(g.resumen().promedio())));
        tabla.getColumns().add(col("Mediana", g -> num(g.resumen().mediana())));
        tabla.getColumns().add(col("Minimo", g -> num(g.resumen().minimo())));
        tabla.getColumns().add(col("Maximo", g -> num(g.resumen().maximo())));
        tabla.getColumns().add(col("Valor", g -> num(g.valor())));
        tabla.getColumns().add(col("Var. abs.", g -> g.variacion() == null ? "" : num(g.variacion().absoluta())));
        tabla.getColumns().add(col("Var. %", g -> g.variacion() == null ? ""
                : g.variacion().porcentual() == null ? "n/c" : Conversor.numero(g.variacion().porcentual()) + " %"));
        tabla.getColumns().add(col("Observacion", g -> g.variacion() == null || g.variacion().aviso() == null ? "" : g.variacion().aviso()));
        tabla.setPlaceholder(new Label("Presione 'Calcular' para generar el analisis."));
        tabla.setOnMouseClicked(e -> {
            Grupo g = tabla.getSelectionModel().getSelectedItem();
            if (e.getClickCount() == 2 && g != null) Ui.intentar(() -> verOrigen(g));
        });
    }

    private static TableColumn<Grupo, String> col(String t, java.util.function.Function<Grupo, String> fn) {
        TableColumn<Grupo, String> c = new TableColumn<>(t);
        c.setCellValueFactory(x -> new SimpleStringProperty(fn.apply(x.getValue())));
        return c;
    }

    private static String num(Double d) { return d == null ? "-" : Conversor.numero(d); }

    // ---- calculo --------------------------------------------------------------------------------------------------

    private Parametros parametros() {
        Conjunto cj = selector.getValue();
        if (cj == null) throw new AppException("Elija un conjunto de datos.");
        List<Filtro> fl = new ArrayList<>();
        for (javafx.scene.Node n : filtrosBox.getChildren()) fl.add(((FiltroRow) n).filtro());
        return new Parametros(cj.id(), medida.getValue() == null ? null : medida.getValue().id(),
                grupo.getValue() == null ? null : grupo.getValue().id(), periodo.getValue(),
                funcion.getValue(), fl);
    }

    private void calcular() {
        Parametros p = parametros();
        Ui.segundoPlano(() -> EstadisticaService.analizar(p), a -> {
            ultimo = a;
            ultimosParametros = p;
            mostrar();
        });
    }

    private void mostrar() {
        tabla.getItems().setAll(ultimo.grupos());
        Resumen r = ultimo.total();
        kpis.getChildren().setAll(
                kpi("Registros", String.valueOf(ultimo.registrosFiltrados())),
                kpi("Validos", String.valueOf(r.validos())),
                kpi("Suma", num(r.validos() == 0 ? null : r.suma())),
                kpi("Promedio", num(r.promedio())),
                kpi("Mediana", num(r.mediana())),
                kpi("Minimo", num(r.minimo())),
                kpi("Maximo", num(r.maximo())));
        avisos.setText(String.join(" ", ultimo.avisos()));
        dibujarGrafico();
    }

    private static VBox kpi(String titulo, String valor) {
    Label t = new Label(titulo);
    t.getStyleClass().add("kpi-titulo");

    Label v = new Label(valor);
    v.getStyleClass().add("kpi-valor");

    VBox b = new VBox(4, t, v);
    b.getStyleClass().add("kpi-card");
    b.setPadding(new Insets(12));

    return b;
}

   
@SuppressWarnings("unchecked")
private void dibujarGrafico() {
    graficoBox.getChildren().clear();

    // Ocultar el espacio del gráfico cuando no hay resultados.
    if (ultimo == null || ultimo.grupos().isEmpty()) {
        graficoBox.setVisible(false);
        graficoBox.setManaged(false);
        return;
    }

    // Mostrar el gráfico cuando hay resultados.
    graficoBox.setManaged(true);
    graficoBox.setVisible(true);

    CategoryAxis x = new CategoryAxis();
    NumberAxis y = new NumberAxis();

    XYChart<String, Number> ch = tglLineas.isSelected()
            ? new LineChart<>(x, y)
            : new BarChart<>(x, y);

    ch.setAnimated(false);
    ch.setLegendVisible(false);

    Funcion f = ultimosParametros.idMedida() == null
            ? Funcion.CANTIDAD
            : ultimosParametros.funcion();

    y.setLabel(f.name());

    XYChart.Series<String, Number> s = new XYChart.Series<>();

    ultimo.grupos().stream()
            .limit(40)
            .forEach(g -> {
                if (g.valor() != null) {
                    s.getData().add(
                            new XYChart.Data<>(g.etiqueta(), g.valor())
                    );
                }
            });

    ch.getData().add(s);
    graficoBox.getChildren().add(ch);
}


    private void verOrigen(Grupo g) {
        Conjunto cj = selector.getValue();
        Set<Long> ids = new HashSet<>(g.idsRegistros());
        List<Fila> filas = RegistroService.listar(cj.id()).stream().filter(f -> ids.contains(f.id())).toList();
        TableView<Fila> t = new TableView<>();
        for (Campo c : campos) {
            TableColumn<Fila, String> col = new TableColumn<>(c.nombre());
            col.setCellValueFactory(f -> new SimpleStringProperty(Conversor.mostrar(c.tipo(), f.getValue().valor(c.id()))));
            t.getColumns().add(col);
        }
        t.getItems().setAll(filas);
        t.setPrefSize(800, 400);
        Dialog<Void> d = new Dialog<>();
        d.setTitle("Registros de origen: " + g.etiqueta() + " (" + filas.size() + ")");
        d.getDialogPane().setContent(t);
        d.getDialogPane().getButtonTypes().add(ButtonType.CLOSE);
        d.showAndWait();
    }

    // ---- analisis guardados ----------------------------------------------------------------------------------------

    private void guardar() {
        Parametros p = parametros();
        TextInputDialog d = new TextInputDialog();
        d.setHeaderText("Nombre del analisis");
        Optional<String> nombre = d.showAndWait().map(String::trim).filter(s -> !s.isEmpty());
        if (nombre.isEmpty()) return;
        Db.tx(c -> {
            AnalisisRepo.guardar(c, Sesion.idEmpresa(), Sesion.usuario().id(), p.idConjunto(), nombre.get(),
                    GSON.toJson(p.filtros()), GSON.toJson(new Guardado(p.idMedida(), p.idGrupo(), p.periodo().name(), p.funcion().name())));
            Auditor.log(c, "GUARDAR_ANALISIS", "analisis_guardado", p.idConjunto(), java.util.Map.of("nombre", nombre.get()));
            return null;
        });
        cambioConjuntoSinReset(p.idConjunto());
    }

   private void cambioConjuntoSinReset(long idConjunto) {
    List<AnalisisRepo.Entrada> entradas =
    Db.con(c -> AnalisisRepo.listar(c, Sesion.idEmpresa(), idConjunto));

    guardados.getItems().setAll(entradas);
   }

    private void cargarGuardado() {
        AnalisisRepo.Entrada e = guardados.getValue();
        if (e == null) return;
        Guardado g = GSON.fromJson(e.parametrosJson(), Guardado.class);
        List<Filtro> fl = GSON.fromJson(e.filtrosJson(), new TypeToken<List<Filtro>>() {}.getType());
        medida.setValue(campos.stream().filter(c -> g.idMedida() != null && c.id() == g.idMedida()).findFirst().orElse(null));
        grupo.setValue(campos.stream().filter(c -> g.idGrupo() != null && c.id() == g.idGrupo()).findFirst().orElse(null));
        periodo.setValue(Periodo.valueOf(g.periodo()));
        funcion.setValue(Funcion.valueOf(g.funcion()));
        filtrosBox.getChildren().clear();
        if (fl != null) for (Filtro f : fl) { FiltroRow r = new FiltroRow(); r.cargar(f); filtrosBox.getChildren().add(r); }
        calcular();
    }

    private void borrarGuardado() {
        AnalisisRepo.Entrada e = guardados.getValue();
        if (e == null || !Ui.confirmar("Eliminar el analisis '" + e.nombre() + "'?")) return;
        Db.con(c -> { AnalisisRepo.eliminar(c, Sesion.idEmpresa(), e.id()); return null; });
        cambioConjuntoSinReset(e.idConjunto());
    }

    // ---- exportacion ------------------------------------------------------------------------------------------------

    private void exportar(Formato f) {
        if (ultimo == null) { Ui.error("Primero calcule un analisis para exportar."); return; }
        FileChooser fc = new FileChooser();
        String ext = f.name().toLowerCase();
        fc.setInitialFileName("analisis_" + selector.getValue().nombre().replaceAll("\\W+", "_") + "." + ext);
        fc.getExtensionFilters().add(new FileChooser.ExtensionFilter(f.name(), "*." + ext));
        java.io.File file = fc.showSaveDialog(getScene().getWindow());
        if (file == null) return;
        Path destino = file.toPath();
        ExportService.Datos datos = datos();
        Ui.segundoPlano(() -> { ExportService.exportar(destino, f, datos); return destino; },
                p -> Ui.info("Exportacion completada:\n" + p));
    }

    private ExportService.Datos datos() {
        Parametros p = ultimosParametros;
        Map<Long, Campo> porId = campos.stream().collect(Collectors.toMap(Campo::id, c -> c));
        List<String> par = new ArrayList<>();
        par.add("Conjunto: " + selector.getValue().nombre());
        par.add("Medida: " + (p.idMedida() == null ? "(conteo de registros)" : porId.get(p.idMedida()).nombre())
                + " | Funcion: " + (p.idMedida() == null ? Funcion.CANTIDAD : p.funcion()));
        par.add("Agrupacion: " + (p.idGrupo() == null ? "(sin agrupar)" : porId.get(p.idGrupo()).nombre()
                + (porId.get(p.idGrupo()).tipo() == TipoDato.FECHA ? " | Periodo: " + p.periodo() : "")));
        if (p.filtros().isEmpty()) par.add("Filtros: ninguno");
        for (Filtro fl : p.filtros()) {
            Campo c = porId.get(fl.idCampo());
            par.add("Filtro: " + (c == null ? "?" : c.nombre()) + " " + fl.op() + " " + fl.v1()
                    + (fl.op() == Op.ENTRE ? " y " + fl.v2() : ""));
        }
        par.add("Registros incluidos: " + ultimo.registrosFiltrados());
        par.addAll(ultimo.avisos());
        List<String> enc = List.of("Grupo", "Registros", "Validos", "Suma", "Promedio", "Mediana", "Minimo", "Maximo",
                "Valor", "Var. abs.", "Var. %", "Observacion");
        List<List<Object>> filas = new ArrayList<>();
        for (Grupo g : ultimo.grupos()) {
            Resumen r = g.resumen();
            filas.add(Arrays.asList(g.etiqueta(), r.registros(), r.validos(), r.validos() == 0 ? null : r.suma(), r.promedio(),
                    r.mediana(), r.minimo(), r.maximo(), g.valor(),
                    g.variacion() == null ? null : g.variacion().absoluta(),
                    g.variacion() == null ? null : g.variacion().porcentual(),
                    g.variacion() == null || g.variacion().aviso() == null ? "" : g.variacion().aviso()));
        }
        return new ExportService.Datos("Analisis de " + selector.getValue().nombre(), par, enc, filas,
                ultimo.grupos().stream().map(Grupo::etiqueta).toList(), ultimo.grupos().stream().map(Grupo::valor).toList());
    }

    // ---- editor de un filtro ------------------------------------------------------------------------------------------

    private final class FiltroRow extends HBox {
        private final ComboBox<Campo> campo = new ComboBox<>();
        private final ComboBox<Op> op = new ComboBox<>();
        private final TextField v1 = new TextField(), v2 = new TextField();

        FiltroRow() {
            super(6);
            campo.getItems().addAll(campos);
            op.getItems().addAll(Op.values());
            op.setValue(Op.IGUAL);
            v1.setPromptText("valor / desde");
            v2.setPromptText("hasta");
            v2.setDisable(true);
            op.setOnAction(e -> v2.setDisable(op.getValue() != Op.ENTRE));
            Button quitar = new Button("Quitar");
            quitar.setOnAction(e -> filtrosBox.getChildren().remove(this));
            getChildren().addAll(new Label("Filtro:"), campo, op, v1, v2, quitar);
        }

        Filtro filtro() {
            if (campo.getValue() == null) throw new AppException("Elija un campo en cada filtro o quite el filtro vacio.");
            return new Filtro(campo.getValue().id(), op.getValue(), v1.getText(), v2.getText());
        }

        void cargar(Filtro f) {
            campos.stream().filter(c -> c.id() == f.idCampo()).findFirst().ifPresent(campo::setValue);
            op.setValue(f.op());
            v1.setText(f.v1());
            v2.setText(f.v2());
            v2.setDisable(f.op() != Op.ENTRE);
        }
    }
}