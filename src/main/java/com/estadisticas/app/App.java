package com.estadisticas.app;

import com.estadisticas.config.Config;
import com.estadisticas.db.Db;
import com.estadisticas.service.AuthService;
import com.estadisticas.ui.LoginView;
import com.estadisticas.ui.MainView;
import com.estadisticas.ui.Ui;
import javafx.application.Application;
import javafx.application.Platform;
import javafx.stage.Stage;

public class App extends Application{
    private Stage stage;

    @Override 
    public void start(Stage primaryStage) {
        this.stage = primaryStage;
        try {
            Db.iniciar(Config.rutaBd());
            if (!AuthService.hayEmpresa() && !LoginView.configuracionInicial()) {
                Platform.exit();
                return;
            }
            irALogin();
        } catch (RuntimeException e) {
            Ui.error(Ui.mensaje(e));
            Platform.exit();
        }
    }

    private void irALogin() {
        LoginView.mostrar(stage, u -> MainView.mostrar(stage, this::cerrarSesion));
    }

    private void cerrarSesion() {
        try { 
            AuthService.logout(); 

        } catch (RuntimeException e) {
            com.estadisticas.model.Sesion.cerrar();
        }
        irALogin();
    }

    public static void main(String[] args) {
        launch(args);
    }
}
