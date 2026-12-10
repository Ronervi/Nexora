package com.estadisticas.ui;

import com.estadisticas.config.Config;
import com.estadisticas.db.Db;
import com.estadisticas.model.*;
import com.estadisticas.repo.AuditoriaRepo;
import com.estadisticas.service.AuthService;
import com.estadisticas.service.BackupService;
import com.estadisticas.util.AppException;
import javafx.beans.property.SimpleStringProperty;
import javafx.geometry.Insets;
import javafx.scene.control.*;
import javafx.scene.layout.*;
import javafx.stage.FileChooser;

import java.util.List;
import java.nio.file.Path;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;

/** Usuarios, empresa, respaldo y auditoria. Solo para administradores (excepto cambio de contrasena propio). */
public final class AdminView extends TabPane {
    private final TableView<Usuario> usuarios = new TableView<>();
    private final TableView<AuditoriaRepo.Entrada> auditoria = new TableView<>();

    public AdminView(Runnable alRestaurar) {
    setTabClosingPolicy(TabClosingPolicy.UNAVAILABLE);

    getStyleClass().add("admin-view");

    Tab tabUsuarios = new Tab("Usuarios", usuariosPane());
    Tab tabEmpresa = new Tab("Empresa y formatos", empresaPane());
    Tab tabRespaldo = new Tab("Respaldo", respaldoPane(alRestaurar));
    Tab tabAuditoria = new Tab("Auditoria", auditoriaPane());

    getTabs().addAll(tabUsuarios, tabEmpresa, tabRespaldo, tabAuditoria);

    refrescar();
}

    public void refrescar() {
        Ui.intentar(() -> {
            usuarios.getItems().setAll(AuthService.listarUsuarios());
            cargarAuditoria();
        });
    }

    // ---- usuarios --------------------------------------------------------------------------------------------

    private Pane usuariosPane() {
        usuarios.getColumns().add(AdminView.<Usuario>col("Nombre", Usuario::nombre));
        usuarios.getColumns().add(AdminView.<Usuario>col("Correo", Usuario::email));
        usuarios.getColumns().add(AdminView.<Usuario>col("Rol", u -> u.rol().name()));
        usuarios.getColumns().add(AdminView.<Usuario>col("Estado", u -> u.activo() ? "Activo" : "Inactivo"));
        Button nuevo = Ui.boton("Nuevo usuario", this::nuevoUsuario);
        Button editar = Ui.boton("Editar rol / estado", this::editarUsuario);
        Button pass = Ui.boton("Cambiar contrasena", this::cambiarPass);
        VBox v = new VBox(6, usuarios, Ui.fila(nuevo, editar, pass));
       v.setPadding(new Insets(16));
v.getStyleClass().add("admin-panel");
VBox.setVgrow(usuarios, Priority.ALWAYS);
usuarios.getStyleClass().add("admin-tabla");
        return v;
    }

    private void nuevoUsuario() {
        TextField nombre = new TextField(), email = new TextField();
        PasswordField pass = new PasswordField();
        ComboBox<Rol> rol = new ComboBox<>();
        rol.getItems().addAll(Rol.values());
        rol.setValue(Rol.ANALISTA);
        GridPane g = grid();
        g.addRow(0, new Label("Nombre:"), nombre);
        g.addRow(1, new Label("Correo:"), email);
        g.addRow(2, new Label("Contrasena (min. 8):"), pass);
        g.addRow(3, new Label("Rol:"), rol);
        dialogo("Nuevo usuario", g, () -> AuthService.crearUsuario(nombre.getText(), email.getText(), pass.getText().toCharArray(), rol.getValue()));
    }

    private void editarUsuario() {
        Usuario u = usuarios.getSelectionModel().getSelectedItem();
        if (u == null) return;
        TextField nombre = new TextField(u.nombre());
        ComboBox<Rol> rol = new ComboBox<>();
        rol.getItems().addAll(Rol.values());
        rol.setValue(u.rol());
        CheckBox activo = new CheckBox("Activo");
        activo.setSelected(u.activo());
        GridPane g = grid();
        g.addRow(0, new Label("Nombre."), nombre);
        g.addRow(1, new Label("Rol:"), rol);
        g.addRow(2, new Label(""), activo);
        dialogo("Editar usuario", g, () -> AuthService.modificarUsuario(u, nombre.getText(), rol.getValue(), activo.isSelected()));
    }

    private void cambiarPass() {
        Usuario u = usuarios.getSelectionModel().getSelectedItem();
        if (u == null) return;
        PasswordField p1 = new PasswordField(), p2 = new PasswordField();
        GridPane g = grid();
        g.addRow(0, new Label("Nueva contrasena:"), p1);
        g.addRow(1, new Label("Repetir:"), p2);
        dialogo("Cambiar contrasena de " + u.nombre(), g, () -> {
            if (!p1.getText().equals(p2.getText())) throw new AppException("Las contrasenas no coinciden.");
            AuthService.cambiarContrasena(u, p1.getText().toCharArray());
        });
    }

    // ---- empresa ---------------------------------------------------------------------------------------------------------------------

    private Pane empresaPane() {
        Empresa e = AuthService.empresa();
        TextField nombre = new TextField(e.nombre()), ident = new TextField(e.identificacion() == null ? "" : e.identificacion());
        TextField moneda = new TextField(e.moneda()), zona = new TextField(e.zonaHoraria());
        TextField fmt = new TextField(Config.formatoFecha());
        GridPane g = grid();
        g.addRow(0, new Label("Nombre:"), nombre);
        g.addRow(1, new Label("CUIT / Identificacion:"), ident);
        g.addRow(2, new Label("Moneda:"), moneda);
        g.addRow(3, new Label("Zona horaria:"), zona);
        g.addRow(4, new Label("Formato de fecha:"), fmt);
        g.add(new Label("Ejemplos: dd/MM/yyyy, yyyy-MM-dd, dd-MM-yyyy"), 1, 5);
        Button guardar = Ui.boton("Guardar", () -> {
            try { java.time.format.DateTimeFormatter.ofPattern(fmt.getText()).format(LocalDate.now()); }
            catch (RuntimeException ex) { throw new AppException("El formato de fecha no es valido."); }
            AuthService.actualizarEmpresa(nombre.getText(), ident.getText(), moneda.getText(), zona.getText());
            Config.set("formatoFecha", fmt.getText());
            Ui.info("Datos guardados.");
        });
        guardar.setDisable(!Sesion.puede(Permiso.CONFIGURAR_EMPRESA));
        VBox v = new VBox(10, g, guardar);
       v.setPadding(new Insets(20));
v.getStyleClass().add("admin-panel");
return v;
    }

    // ---- respaldo -----------------------------------------------------------------------------------------------------------------------

    private Pane respaldoPane(Runnable alRestaurar) {
        Label ruta = new Label("Base de datos actual: " + Db.archivo());
        Button crear = Ui.boton("Crear copia de seguridad...", () -> {
            FileChooser fc = new FileChooser();
            fc.setInitialFileName(BackupService.nombreSugerido());
            fc.getExtensionFilters().add(new FileChooser.ExtensionFilter("Base SQLite", "*.db"));
            java.io.File f = fc.showSaveDialog(getScene().getWindow());
            if (f == null) return;
            Path destino = f.toPath();
            Ui.segundoPlano(() -> { BackupService.crear(destino); return destino; },
        p -> Ui.info("Copia creada y verificada:\n" + p));
        });
        Button restaurar = Ui.boton("Restaurar copia...", () -> {
            FileChooser fc = new FileChooser();
            fc.getExtensionFilters().add(new FileChooser.ExtensionFilter("Base SQLite", "*.db"));
            java.io.File f = fc.showOpenDialog(getScene().getWindow());
            if (f == null) return;
            if (!Ui.confirmar("Se reemplazaran TODOS los datos actuales por los de la copia.\nSe guardara una copia de seguridad previa. Continuar?")) return;
            Path origen = f.toPath();
            Ui.segundoPlano(() -> { BackupService.restaurar(origen); return true; }, ok -> {
                Ui.info("Copia restaurada y verificada. Debera iniciar sesion nuevamente.");
                alRestaurar.run();
            });
        });
        boolean permiso = Sesion.puede(Permiso.RESPALDO);
        crear.setDisable(!permiso); restaurar.setDisable(!permiso);
        VBox v = new VBox(10, ruta, Ui.fila(crear, restaurar));
        v.setPadding(new Insets(20));
v.getStyleClass().add("admin-panel");
ruta.getStyleClass().add("admin-ruta");
return v;
    }

    // ---- auditoria --------------------------------------------------------------------------------------------------------------------------------------------------

    private Pane auditoriaPane() {
        auditoria.getColumns().add(AdminView.<AuditoriaRepo.Entrada>col("Fecha (UTC)", AuditoriaRepo.Entrada::fecha));
        auditoria.getColumns().add(AdminView.<AuditoriaRepo.Entrada>col("Usuario", AuditoriaRepo.Entrada::usuario));
        auditoria.getColumns().add(AdminView.<AuditoriaRepo.Entrada>col("Accion", AuditoriaRepo.Entrada::accion));
        auditoria.getColumns().add(AdminView.<AuditoriaRepo.Entrada>col("Entidad", AuditoriaRepo.Entrada::entidad));
        auditoria.getColumns().add(AdminView.<AuditoriaRepo.Entrada>col("Id", e -> e.idEntidad() == null ? "" : e.idEntidad()));
        auditoria.getColumns().add(AdminView.<AuditoriaRepo.Entrada>col("Detalle", e -> e.detalle() == null ? "" : e.detalle()));
        Button act = Ui.boton("Actualizar", this::cargarAuditoria);
        VBox v = new VBox(6, act, auditoria);
       v.setPadding(new Insets(16));
v.getStyleClass().add("admin-panel");
auditoria.getStyleClass().add("admin-tabla");
VBox.setVgrow(auditoria, Priority.ALWAYS);
        return v;
    }

   private void cargarAuditoria() {
    if (!Sesion.puede(Permiso.VER_AUDITORIA)) return;

    List<AuditoriaRepo.Entrada> entradas =
    Db.con(c -> AuditoriaRepo.listar(c, Sesion.idEmpresa(), 500));

    auditoria.getItems().setAll(entradas);
   }

    // ---- utilidades --------------------------------------------------------------------------------------------------------------------------------------------------

    private static <T> TableColumn<T, String> col(String t, java.util.function.Function<T, String> fn) {
        TableColumn<T, String> c = new TableColumn<>(t);
        c.setCellValueFactory(x -> new SimpleStringProperty(fn.apply(x.getValue())));
        return c;
    }

    private static GridPane grid() {
        GridPane g = new GridPane();
        g.setHgap(8); g.setVgap(8); g.setPadding(new Insets(12));
        return g;
    }

    private void dialogo(String titulo, GridPane g, Runnable accion) {
        Dialog<ButtonType> d = new Dialog<>();
        d.setTitle(titulo);
        d.getDialogPane().setContent(g);
        d.getDialogPane().getButtonTypes().addAll(ButtonType.OK, ButtonType.CANCEL);
        d.getDialogPane().lookupButton(ButtonType.OK).addEventFilter(javafx.event.ActionEvent.ACTION, ev -> {
            try { accion.run(); } catch (RuntimeException ex) { ev.consume(); Ui.error(Ui.mensaje(ex)); }
        });
        if (d.showAndWait().filter(b -> b == ButtonType.OK).isPresent()) refrescar();
    }
    
}
