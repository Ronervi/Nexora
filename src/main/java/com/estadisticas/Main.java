package com.estadisticas;

import java.sql.Connection;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;

import javafx.application.Application;
import javafx.scene.Scene;
import javafx.scene.control.Label;
import javafx.scene.control.TextArea;
import javafx.scene.layout.VBox;
import javafx.stage.Stage;

public class Main extends Application {

    @Override
    public void start(Stage ventana) {
        TextArea resultados = new TextArea();
        resultados.setEditable(false);
        resultados.setWrapText(true);

        try (Connection conexion = ConexionDB.conectar();
           Statement consulta = conexion.createStatement();
           ResultSet datos = consulta.executeQuery(
            "SELECT * FROM conjunto_datos")) {

                StringBuilder texto = new StringBuilder(
                   "Conjunto de datos guardados:\n\n");

                   int cantidad = 0;

                    while (datos.next()) {
                        cantidad++;

                        texto.append("Conjunto ")
                        .append(cantidad)
                        .append(":\n");

                       int totalColumnas = datos.getMetaData().getColumnCount();

                        for (int i = 1; i <= totalColumnas; i++) {
                            String nombre = datos.getMetaData()
                            .getColumnName(i);
                            String valor = datos.getString(i);

                            texto.append(" ")
                            .append(nombre)
                            .append(": ")
                            .append(valor == null ? "(sin dato)" : valor)
                            .append("\n");
                        }

                        texto.append("\n");
                    }

                    if (cantidad == 0) {
                        texto.append("No hay conjuntos de datos guardados.");
                    }

                    resultados.setText(texto.toString());

                    } catch (SQLException e) {
                        resultados.setText(
                            "Error al consultar los conjuntos de datos:\n"
                        + e.getMessage());
                        e.printStackTrace();
                    }

                    VBox contenido = new VBox(
                        10,
                        new Label("Estadísticas Empresariales"),
                        resultados
                    );
                    contenido.setStyle("-fx-padding: 20;");

                    ventana.setTitle("Conjunto de datos");
                    ventana.setScene(new Scene(contenido, 800, 500));
                    ventana.show();

                }
    public static void main(String[] args) {
        launch(args);
    }
}