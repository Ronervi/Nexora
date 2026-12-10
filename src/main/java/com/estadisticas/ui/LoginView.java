
package com.estadisticas.ui;

import com.estadisticas.model.Usuario;
import com.estadisticas.service.AuthService;
import com.estadisticas.config.TemaService;
import com.estadisticas.util.AppException;

import javafx.geometry.Insets;
import javafx.scene.Scene;
import javafx.scene.control.*;
import javafx.scene.layout.GridPane;
import javafx.scene.layout.VBox;
import javafx.stage.Stage;

import java.util.function.Consumer;

public final class LoginView {

    private LoginView() {}

    public static void mostrar(Stage stage, Consumer<Usuario> alIngresar) {

        TabPane pestañas = new TabPane();

        // =========================
        // PESTAÑA: INICIAR SESIÓN
        // =========================

        TextField cuitLogin = new TextField();
        cuitLogin.setPromptText("Ej.: 20-12345678-3");

        TextField emailLogin = new TextField();
        emailLogin.setPromptText("correo@empresa.com");

        PasswordField passLogin = new PasswordField();
        passLogin.setPromptText("Contraseña");

        Label estadoLogin = new Label();
        estadoLogin.setWrapText(true);

        Button entrar = new Button("Iniciar sesión");
        entrar.setDefaultButton(true);

        entrar.setOnAction(e -> {
            try {
                Usuario usuario = AuthService.login(
                    cuitLogin.getText(),
                    emailLogin.getText(),
                    passLogin.getText().toCharArray()
                );

                passLogin.clear();
                alIngresar.accept(usuario);

            } catch (RuntimeException ex) {
                estadoLogin.setText("Error: " + Ui.mensaje(ex));
            }
        });

        GridPane formularioLogin = new GridPane();
        formularioLogin.setHgap(10);
        formularioLogin.setVgap(12);
        formularioLogin.addRow(0, new Label("CUIT de la empresa:"), cuitLogin);
        formularioLogin.addRow(1, new Label("Correo electrónico:"), emailLogin);
        formularioLogin.addRow(2, new Label("Contraseña:"), passLogin);

        VBox contenidoLogin = new VBox(
            15,
            formularioLogin,
            entrar,
            estadoLogin
        );

        contenidoLogin.setPadding(new Insets(20));

        Tab tabLogin = new Tab("Iniciar sesión", contenidoLogin);
        tabLogin.setClosable(false);

        // =========================
        // PESTAÑA: REGISTRAR EMPRESA
        // =========================

        TextField nombreEmpresa = new TextField();
        nombreEmpresa.setPromptText("Nombre de la empresa");

        TextField cuitEmpresa = new TextField();
        cuitEmpresa.setPromptText("Ej.: 20-12345678-3");

        TextField moneda = new TextField("ARS");
        moneda.setPromptText("Ej.: ARS");

        TextField nombreAdmin = new TextField();
        nombreAdmin.setPromptText("Nombre y apellido");

        TextField emailAdmin = new TextField();
        emailAdmin.setPromptText("correo@empresa.com");

        PasswordField passAdmin = new PasswordField();
        passAdmin.setPromptText("Mínimo 8 caracteres");

        PasswordField repetirPass = new PasswordField();
        repetirPass.setPromptText("Repetir contraseña");

        Label estadoRegistro = new Label();
        estadoRegistro.setWrapText(true);

        Button registrar = new Button("Registrar empresa");

        registrar.setOnAction(e -> {
            try {

                if (!passAdmin.getText().equals(repetirPass.getText())) {
                    throw new AppException("Las contraseñas no coinciden.");
                }

                AuthService.registrarEmpresa(
                    nombreEmpresa.getText(),
                    cuitEmpresa.getText(),
                    moneda.getText(),
                    nombreAdmin.getText(),
                    emailAdmin.getText(),
                    passAdmin.getText().toCharArray()
                );

                // Iniciar sesión automáticamente después del registro.
                Usuario usuario = AuthService.login(
                    cuitEmpresa.getText(),
                    emailAdmin.getText(),
                    passAdmin.getText().toCharArray()
                );

                passAdmin.clear();
                repetirPass.clear();

                alIngresar.accept(usuario);

            } catch (RuntimeException ex) {
                estadoRegistro.setText("Error: " + Ui.mensaje(ex));
            }
        });

        GridPane formularioRegistro = new GridPane();
        formularioRegistro.setHgap(10);
        formularioRegistro.setVgap(10);

        formularioRegistro.addRow(0, new Label("Nombre de la empresa:"), nombreEmpresa);
        formularioRegistro.addRow(1, new Label("CUIT:"), cuitEmpresa);
        formularioRegistro.addRow(2, new Label("Moneda:"), moneda);
        formularioRegistro.addRow(3, new Label("Nombre del administrador:"), nombreAdmin);
        formularioRegistro.addRow(4, new Label("Correo electrónico:"), emailAdmin);
        formularioRegistro.addRow(5, new Label("Contraseña:"), passAdmin);
        formularioRegistro.addRow(6, new Label("Repetir contraseña:"), repetirPass);

        Label aclaracion = new Label(
            "Al registrar la empresa, este usuario será su administrador principal."
        );
        aclaracion.setWrapText(true);

        VBox contenidoRegistro = new VBox(
            12,
            formularioRegistro,
            aclaracion,
            registrar,
            estadoRegistro
        );

        contenidoRegistro.setPadding(new Insets(20));

        ScrollPane desplazamiento = new ScrollPane(contenidoRegistro);
        desplazamiento.setFitToWidth(true);
        desplazamiento.setHbarPolicy(ScrollPane.ScrollBarPolicy.NEVER);

        Tab tabRegistro = new Tab("Registrar empresa", desplazamiento);
        tabRegistro.setClosable(false);

        // =========================
        // VENTANA PRINCIPAL
        // =========================

        pestañas.getTabs().addAll(tabLogin, tabRegistro);

        Label titulo = new Label("Estadísticas Empresariales");
        titulo.setStyle("-fx-font-size: 21px; -fx-font-weight: bold;");

        Label subtitulo = new Label(
            "Gestione y analice los datos de su empresa."
        );

        VBox raiz = new VBox(
            12,
            titulo,
            subtitulo,
            pestañas
        );

        raiz.setPadding(new Insets(24));
        raiz.getStyleClass().add("login-view");

        Scene escena = new Scene(raiz, 650, 570);

        var css = LoginView.class.getResource("/estilos.css");

        if (css != null) {
            escena.getStylesheets().add(css.toExternalForm());
        } else {
            System.err.println("No se encontro estilos.css");
        }

        TemaService.aplicarTema(escena);

        stage.setScene(escena);
        stage.setTitle("Estadísticas Empresariales");
        stage.setMinWidth(600);
        stage.setMinHeight(520);
        stage.show();

        cuitLogin.requestFocus();
    }

    /**
     * Configuración inicial antigua.
     * Se conserva por compatibilidad con el código existente.
     */
    public static boolean configuracionInicial() {

        Dialog<ButtonType> d = new Dialog<>();
        d.setTitle("Configuración inicial");
        d.setHeaderText("Registre su empresa y el administrador principal");

        TextField empresa = new TextField();
        TextField ident = new TextField();
        TextField moneda = new TextField("ARS");
        TextField nombre = new TextField();
        TextField email = new TextField();

        PasswordField pass = new PasswordField();
        PasswordField pass2 = new PasswordField();

        GridPane g = new GridPane();
        g.setHgap(8);
        g.setVgap(8);
        g.setPadding(new Insets(12));

        String[] etiquetas = {
            "Empresa:",
            "CUIT / Identificación:",
            "Moneda (3 letras):",
            "Nombre del administrador:",
            "Correo:",
            "Contraseña (mín. 8):",
            "Repetir contraseña:"
        };

        javafx.scene.Node[] campos = {
            empresa, ident, moneda, nombre, email, pass, pass2
        };

        for (int i = 0; i < etiquetas.length; i++) {
            g.addRow(i, new Label(etiquetas[i]), campos[i]);
        }

        d.getDialogPane().setContent(g);
        d.getDialogPane().getButtonTypes().addAll(
            ButtonType.OK,
            ButtonType.CANCEL
        );

        d.getDialogPane()
            .lookupButton(ButtonType.OK)
            .addEventFilter(
                javafx.event.ActionEvent.ACTION,
                ev -> {
                    try {
                        if (!pass.getText().equals(pass2.getText())) {
                            throw new AppException(
                                "Las contraseñas no coinciden."
                            );
                        }

                        AuthService.crearEmpresaConAdmin(
                            empresa.getText(),
                            ident.getText(),
                            moneda.getText(),
                            nombre.getText(),
                            email.getText(),
                            pass.getText().toCharArray()
                        );

                    } catch (RuntimeException ex) {
                        ev.consume();
                        Ui.error(Ui.mensaje(ex));
                    }
                }
            );

        return d.showAndWait()
            .filter(b -> b == ButtonType.OK)
            .isPresent();
    }
}
