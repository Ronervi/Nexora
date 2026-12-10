
package com.estadisticas.ui;

import com.estadisticas.model.*;
import com.estadisticas.config.TemaService;
import javafx.geometry.Insets;
import javafx.scene.Scene;
import javafx.scene.control.*;
import javafx.scene.layout.*;
import javafx.stage.Stage;

public final class MainView {
    private MainView() {}

    public static void mostrar(Stage stage, Runnable alCerrarSesion) {
        Usuario u = Sesion.usuario();

        TabPane tabs = new TabPane();
        tabs.setTabClosingPolicy(TabPane.TabClosingPolicy.UNAVAILABLE);
        tabs.getStyleClass().add("navegacion-principal");

        DashboardView dash = new DashboardView();
        RegistrosView regs = new RegistrosView();
        ImportView imp = new ImportView();

        Tab tDash = tab("Dashboard", dash, dash::refrescar);
        Tab tRegs = tab("Registros", regs, regs::refrescar);

        tabs.getTabs().addAll(tDash, tRegs);

        if (Sesion.puede(Permiso.IMPORTAR)) {
            tabs.getTabs().add(tab("Importar", imp, imp::refrescar));
        }

        ConjuntosView conj = new ConjuntosView();
        tabs.getTabs().add(tab("Conjuntos y campos", conj, conj::refrescar));

        if (Sesion.puede(Permiso.GESTIONAR_USUARIOS)) {
            AdminView admin = new AdminView(alCerrarSesion);
            tabs.getTabs().add(tab("Administracion", admin, admin::refrescar));
        }

        dash.refrescar();

        Label quien = new Label(u.nombre() + "  |  Rol: " + u.rol());
        quien.getStyleClass().add("usuario-info");

       Button btnTema = new Button();
btnTema.getStyleClass().add("boton-secundario");

Button salir = new Button("Cerrar sesion");
salir.getStyleClass().add("boton-cerrar-sesion");
salir.setOnAction(e -> alCerrarSesion.run());

        Region espacio = new Region();
        HBox.setHgrow(espacio, Priority.ALWAYS);

        HBox barra = new HBox(8, quien, espacio, btnTema, salir);
        barra.getStyleClass().add("barra-superior");
        barra.setPadding(new Insets(12, 22, 12, 22));

        BorderPane raiz = new BorderPane(tabs);
        raiz.getStyleClass().add("aplicacion-principal");
        raiz.setTop(barra);

        Scene escena = new Scene(raiz, 1180, 720);

        var css = MainView.class.getResource("/estilos.css");

        if (css != null) {
            escena.getStylesheets().add(css.toExternalForm());
        } else {
            System.err.println("No se encontro estilos.css");
        }

        TemaService.aplicarTema(escena);

btnTema.setText(
        TemaService.esTemaOscuro()
                ? "Modo claro"
                : "Modo oscuro"
);

btnTema.setOnAction(e -> {
    TemaService.cambiarTema(escena);

    btnTema.setText(
            TemaService.esTemaOscuro()
                    ? "Modo claro"
                    : "Modo oscuro"
    );
});

        stage.setScene(escena);
        stage.setTitle("Estadísticas Empresariales");
        stage.centerOnScreen();
        stage.show();
    }

    private static Tab tab(String titulo, javafx.scene.Node contenido, Runnable alSeleccionar) {
        Tab t = new Tab(titulo, contenido);
        t.setOnSelectionChanged(e -> {
            if (t.isSelected()) {
                Ui.intentar(alSeleccionar);
            }
        });
        return t;
    }
}
