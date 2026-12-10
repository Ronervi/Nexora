
package com.estadisticas.ui;

import com.estadisticas.db.Db;
import com.estadisticas.model.Sesion;
import com.estadisticas.model.Rol;
import com.estadisticas.service.AuthService;

import javafx.scene.Scene;
import javafx.scene.control.Tab;
import javafx.scene.control.TabPane;
import javafx.scene.layout.BorderPane;
import javafx.stage.Stage;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.testfx.api.FxRobot;
import org.testfx.framework.junit5.ApplicationExtension;
import org.testfx.framework.junit5.Start;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

@ExtendWith(ApplicationExtension.class)
class PruebaMainViewTest {

    private Stage stage;

    @Start
    private void iniciar(Stage stage) throws Exception {
        this.stage = stage;

        Sesion.cerrar();

        Path carpeta = Files.createTempDirectory("estadisticas-ui-");

        Db.iniciar(carpeta.resolve("interfaz.db"));

        AuthService.crearEmpresaConAdmin(
            "Empresa de interfaz",
            "20000000001",
            "ARS",
            "Administrador",
            "admin@interfaz.com",
            "Prueba123".toCharArray()
        );

        AuthService.login(
            "20000000001",
            "admin@interfaz.com",
            "Prueba123".toCharArray()
        );

        MainView.mostrar(stage, () -> {});
    }

    @AfterEach
    void cerrarSesion() {
        Sesion.cerrar();
    }

    @Test
    void mostrarVentanaPrincipalYSusPestanas(FxRobot robot) {

        robot.interact(() -> {
            assertTrue(stage.isShowing());

            Scene escena = stage.getScene();
            assertNotNull(escena);

            assertInstanceOf(
                BorderPane.class,
                escena.getRoot()
            );

            BorderPane raiz = (BorderPane) escena.getRoot();

            assertInstanceOf(
                TabPane.class,
                raiz.getCenter()
            );

            TabPane tabs = (TabPane) raiz.getCenter();

            List<String> titulos = tabs.getTabs()
                .stream()
                .map(Tab::getText)
                .toList();

            assertTrue(titulos.contains("Dashboard"));
            assertTrue(titulos.contains("Registros"));
            assertTrue(titulos.contains("Importar"));
            assertTrue(titulos.contains("Conjuntos y campos"));
            assertTrue(titulos.contains("Administracion"));

            Tab dashboard = tabs.getTabs()
                .stream()
                .filter(t -> t.getText().equals("Dashboard"))
                .findFirst()
                .orElseThrow();

            assertInstanceOf(
                DashboardView.class,
                dashboard.getContent()
            );
        });
    }

    @Test 
    void analistaPuedeImportarPeroNoAdministrar(FxRobot robot) {

        AuthService.crearUsuario(
            "Analista",
        "analista@interfaz.com",
        "Analista123".toCharArray(),
        Rol.ANALISTA
        );

        AuthService.logout();

        AuthService.login(
            "20000000001",
            "analista@interfaz.com",
        "Analista123".toCharArray()
      );

      robot.interact(() -> MainView.mostrar(stage, () -> {}));

      robot.interact(() -> {
        TabPane tabs = (TabPane) stage.getScene()
        .getRoot()
        .lookup(".tab-pane");

        List<String> titulos = tabs.getTabs()
        .stream()
        .map(Tab::getText)
        .toList();

        assertTrue(titulos.contains("Dashboard"));
        assertTrue(titulos.contains("Registros"));
        assertTrue(titulos.contains("Importar"));

        assertFalse(titulos.contains("Administracion"));
      });
    }

    @Test 
    void lectorNoPuedeImportarNiAdministrar(FxRobot robot) {

        AuthService.crearUsuario(
            "Lector",
            "lector@interfaz.com",
            "Lector123".toCharArray(),
            Rol.LECTOR
        );

        AuthService.logout();

        AuthService.login(
            "20000000001",
            "lector@interfaz.com",
            "Lector123".toCharArray()
        );

       robot.interact(() -> MainView.mostrar(stage, () -> {}));

        robot.interact(() -> {
            TabPane tabs = (TabPane) stage.getScene()
            .getRoot()
            .lookup(".tab-pane");

            List<String> titulos = tabs.getTabs()
            .stream()
            .map(Tab::getText)
            .toList();

            assertTrue(titulos.contains("Dashboard"));
            assertTrue(titulos.contains("Registros"));

            assertFalse(titulos.contains("Importar"));
            assertFalse(titulos.contains("Administracion"));
        });
    }


@Test
void navegarPorTodasLasPestanasDelAdministrador(FxRobot robot) {

    robot.interact(() -> {
        TabPane tabs = (TabPane) stage.getScene()
            .getRoot()
            .lookup(".tab-pane");

        for (Tab tab : tabs.getTabs()) {
            tabs.getSelectionModel().select(tab);

            assertTrue(
                tab.isSelected(),
                "No se pudo seleccionar la pestaña: " + tab.getText()
            );

            assertNotNull(
                tab.getContent(),
                "La pestaña no tiene contenido: " + tab.getText()
            );
        }
    });
}

}
