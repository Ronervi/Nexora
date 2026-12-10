
package com.estadisticas.ui;

import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.layout.VBox;
import javafx.stage.Stage;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;

import org.testfx.api.FxRobot;
import org.testfx.framework.junit5.ApplicationExtension;
import org.testfx.framework.junit5.Start;

import java.util.concurrent.atomic.AtomicBoolean;

import static org.junit.jupiter.api.Assertions.*;

@ExtendWith(ApplicationExtension.class)
class PruebaInterfazTest {

    private Button boton;

    private final AtomicBoolean accionEjecutada =
            new AtomicBoolean(false);

    @Start
    private void iniciar(Stage stage) {

        boton = new Button("Probar botón");

        boton.setId("boton-prueba");

        boton.setOnAction(event ->
                accionEjecutada.set(true)
        );

        VBox contenido = new VBox(boton);

        stage.setScene(new Scene(contenido, 300, 150));
        stage.show();
    }

    @Test
    void comprobarFuncionamientoDeBoton(FxRobot robot) {

        robot.interact(() -> {
            assertTrue(boton.isVisible());
            assertFalse(boton.isDisabled());

            boton.fire();
        });

        assertTrue(
                accionEjecutada.get(),
                "La acción del botón debería ejecutarse"
        );
    }
}
