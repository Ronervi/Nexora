package com.estadisticas.ui;

import com.estadisticas.db.Db;
import com.estadisticas.model.*;
import com.estadisticas.repo.ConjuntoRepo;
import com.estadisticas.repo.AnalisisRepo;
import com.estadisticas.service.AuthService;
import com.estadisticas.service.RegistroService;
import com.estadisticas.service.EstadisticaService.Funcion;
import com.estadisticas.service.EstadisticaService.Grupo;

import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Label;
import javafx.scene.control.TableView;
import javafx.scene.control.Button;
import javafx.scene.control.ButtonType;
import javafx.scene.control.DialogPane;
import javafx.scene.layout.FlowPane;
import javafx.scene.layout.VBox;
import javafx.stage.Stage;
import javafx.stage.Window;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.api.extension.ExtendWith;

import org.testfx.framework.junit5.ApplicationExtension;
import org.testfx.framework.junit5.Start;
import org.testfx.api.FxRobot;

import java.lang.reflect.Field;
import java.math.BigDecimal;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.*;

@ExtendWith(ApplicationExtension.class)
class PruebaDashboardViewTest {

    @TempDir
    Path carpetaTemporal;

    private DashboardView dashboard;
    private long idConjunto;

    @Start
    void iniciar(Stage stage) {
        Sesion.cerrar();

        Db.iniciar(carpetaTemporal.resolve("dashboard.db"));

        AuthService.crearEmpresaConAdmin(
            "Empresa de prueba",
            "20000000001",
            "ARS",
            "Administrador",
            "admin@prueba.com",
            "Prueba123".toCharArray()
        );

        Usuario usuario = AuthService.login(
            "20000000001",
            "admin@prueba.com",
            "Prueba123".toCharArray()
        );

        idConjunto = Db.con(c ->
            ConjuntoRepo.insertar(
                c,
                usuario.idEmpresa(),
                usuario.id(),
                "Empleados",
                "Datos del personal"
            )
        );

        Db.con(c -> {
            ConjuntoRepo.insertarCampo(
                c, usuario.idEmpresa(), idConjunto, "Edad", "edad",
                TipoDato.ENTERO, true, false
            );

            ConjuntoRepo.insertarCampo(
                c, usuario.idEmpresa(), idConjunto, "Nombre", "nombre",
                TipoDato.TEXTO, true, false
            );

            return null;
        });

        List<Campo> campos = Db.con(c ->
            ConjuntoRepo.campos(c, usuario.idEmpresa(), idConjunto, true)
        );

        Campo edad = campos.stream()
            .filter(c -> c.nombre().equals("Edad"))
            .findFirst()
            .orElseThrow();

        Campo nombre = campos.stream()
            .filter(c -> c.nombre().equals("Nombre"))
            .findFirst()
            .orElseThrow();

        RegistroService.crear(
            idConjunto,
            Map.of(edad.id(), "25", nombre.id(), "Ana")
        );

        RegistroService.crear(
            idConjunto,
            Map.of(edad.id(), "35", nombre.id(), "Luis")
        );

        RegistroService.crear(
            idConjunto,
            Map.of(edad.id(), "45", nombre.id(), "Marta")
        );

        dashboard = new DashboardView();
        dashboard.refrescar();

        stage.setScene(new Scene(dashboard));
        stage.show();
    }

    @AfterEach
    void cerrarSesion() {
        Sesion.cerrar();
    }

    // TEST 1: Carga del conjunto y sus campos.

    @Test
    void dashboardCargaElConjuntoYLosCampos(FxRobot robot) {

        robot.interact(() -> {
            try {
                Ui.SelectorConjunto selector =
                    obtenerCampo("selector", Ui.SelectorConjunto.class);

                ComboBox<?> medida =
                    obtenerCampo("medida", ComboBox.class);

                ComboBox<?> grupo =
                    obtenerCampo("grupo", ComboBox.class);

                assertTrue(
                    selector.getItems().stream()
                        .anyMatch(c -> c.id() == idConjunto)
                );

                assertTrue(
                    medida.getItems().stream()
                        .filter(java.util.Objects::nonNull)
                        .map(Campo.class::cast)
                        .anyMatch(c -> c.nombre().equals("Edad"))
                );

                assertTrue(
                    grupo.getItems().stream()
                        .filter(java.util.Objects::nonNull)
                        .map(Campo.class::cast)
                        .anyMatch(c -> c.nombre().equals("Nombre"))
                );

            } catch (Exception e) {
                throw new RuntimeException(e);
            }
        });
    }

    // TEST 2: Cálculo de suma y promedio.

    @Test
    void dashboardCalculaSumaYPromedio(FxRobot robot) throws Exception {

        robot.interact(() -> {
            try {
                ComboBox<Campo> medida =
                    obtenerCampo("medida", ComboBox.class);

                ComboBox<Funcion> funcion =
                    obtenerCampo("funcion", ComboBox.class);

                Campo edad = medida.getItems().stream()
                    .filter(java.util.Objects::nonNull)
                    .filter(c -> c.nombre().equals("Edad"))
                    .findFirst()
                    .orElseThrow();

                medida.setValue(edad);
                funcion.setValue(Funcion.SUMA);

            } catch (Exception e) {
                throw new RuntimeException(e);
            }
        });

        robot.clickOn("Calcular");

        esperarResultado(robot, "SUMA");

        assertEquals(
            0,
            new BigDecimal(valorKpi(robot, "Suma").replace(",", "."))
                .compareTo(new BigDecimal("105"))
        );

        robot.interact(() -> {
            try {
                ComboBox<Funcion> funcion =
                    obtenerCampo("funcion", ComboBox.class);

                funcion.setValue(Funcion.PROMEDIO);

            } catch (Exception e) {
                throw new RuntimeException(e);
            }
        });

        robot.clickOn("Calcular");

        esperarResultado(robot, "PROMEDIO");

        assertEquals(
            0,
            new BigDecimal(valorKpi(robot, "Promedio").replace(",", "."))
                .compareTo(new BigDecimal("35"))
        );
    }

    // TEST 3: Agrupación de registros por nombre.

    @Test
    void dashboardAgrupaRegistrosPorNombre(FxRobot robot) throws Exception {

        robot.interact(() -> {
            try {
                ComboBox<Campo> medida =
                    obtenerCampo("medida", ComboBox.class);

                ComboBox<Campo> grupo =
                    obtenerCampo("grupo", ComboBox.class);

                ComboBox<Funcion> funcion =
                    obtenerCampo("funcion", ComboBox.class);

                Campo edad = medida.getItems().stream()
                    .filter(java.util.Objects::nonNull)
                    .filter(c -> c.nombre().equals("Edad"))
                    .findFirst()
                    .orElseThrow();

                Campo nombre = grupo.getItems().stream()
                    .filter(java.util.Objects::nonNull)
                    .filter(c -> c.nombre().equals("Nombre"))
                    .findFirst()
                    .orElseThrow();

                medida.setValue(edad);
                grupo.setValue(nombre);
                funcion.setValue(Funcion.SUMA);

            } catch (Exception e) {
                throw new RuntimeException(e);
            }
        });

        robot.clickOn("Calcular");

        esperarResultado(robot, "SUMA");

        robot.interact(() -> {
            try {
                TableView<Grupo> tabla =
                    obtenerCampo("tabla", TableView.class);

                assertEquals(3, tabla.getItems().size());

                Map<String, Double> resultados =
                    new java.util.HashMap<>();

                for (Grupo g : tabla.getItems()) {
                    resultados.put(g.etiqueta(), g.valor());
                }

                assertTrue(resultados.containsKey("Ana"));
                assertTrue(resultados.containsKey("Luis"));
                assertTrue(resultados.containsKey("Marta"));

                assertEquals(25.0, resultados.get("Ana"), 0.001);
                assertEquals(35.0, resultados.get("Luis"), 0.001);
                assertEquals(45.0, resultados.get("Marta"), 0.001);

            } catch (Exception e) {
                throw new RuntimeException(e);
            }
        });
    }

    // TEST 4: Guardado y carga de un análisis.

    @Test
    void dashboardGuardaYCargaUnAnalisis(FxRobot robot) throws Exception {

        // Configurar los parámetros del análisis.
        robot.interact(() -> {
            try {
                ComboBox<Campo> medida =
                    obtenerCampo("medida", ComboBox.class);

                ComboBox<Campo> grupo =
                    obtenerCampo("grupo", ComboBox.class);

                ComboBox<Funcion> funcion =
                    obtenerCampo("funcion", ComboBox.class);

                Campo edad = medida.getItems().stream()
                    .filter(java.util.Objects::nonNull)
                    .filter(c -> c.nombre().equals("Edad"))
                    .findFirst()
                    .orElseThrow();

                Campo nombre = grupo.getItems().stream()
                    .filter(java.util.Objects::nonNull)
                    .filter(c -> c.nombre().equals("Nombre"))
                    .findFirst()
                    .orElseThrow();

                medida.setValue(edad);
                grupo.setValue(nombre);
                funcion.setValue(Funcion.SUMA);

            } catch (Exception e) {
                throw new RuntimeException(e);
            }
        });

        // Abrir el diálogo para guardar.
        robot.clickOn("Guardar analisis");

        // Ingresar el nombre del análisis.
        robot.write("Analisis de empleados");

        // Confirmar el diálogo.
        robot.interact(() -> {
            boolean encontrado = false;

            for (Window ventana : Window.getWindows()) {
                if (ventana.isShowing()
                        && ventana.getScene() != null
                        && ventana.getScene().getRoot() instanceof DialogPane panel) {

                    Button aceptar =
                        (Button) panel.lookupButton(ButtonType.OK);

                    if (aceptar != null) {
                        aceptar.fire();
                        encontrado = true;
                        break;
                    }
                }
            }

            assertTrue(
                encontrado,
                "No se encontró el botón de confirmación del diálogo"
            );
        });

        // Comprobar que el análisis se guardó.
        robot.interact(() -> {
            try {
                ComboBox<AnalisisRepo.Entrada> guardados =
                    obtenerCampo("guardados", ComboBox.class);

                assertTrue(
                    guardados.getItems().stream()
                        .anyMatch(e -> e.nombre().equals("Analisis de empleados"))
                );

            } catch (Exception e) {
                throw new RuntimeException(e);
            }
        });

        // Cambiar los parámetros para comprobar que se recuperan.
        robot.interact(() -> {
            try {
                ComboBox<Campo> medida =
                    obtenerCampo("medida", ComboBox.class);

                ComboBox<Campo> grupo =
                    obtenerCampo("grupo", ComboBox.class);

                ComboBox<Funcion> funcion =
                    obtenerCampo("funcion", ComboBox.class);

                medida.setValue(null);
                grupo.setValue(null);
                funcion.setValue(Funcion.PROMEDIO);

            } catch (Exception e) {
                throw new RuntimeException(e);
            }
        });

        // Seleccionar el análisis guardado.
        robot.interact(() -> {
            try {
                ComboBox<AnalisisRepo.Entrada> guardados =
                    obtenerCampo("guardados", ComboBox.class);

                AnalisisRepo.Entrada entrada =
                    guardados.getItems().stream()
                        .filter(e -> e.nombre().equals("Analisis de empleados"))
                        .findFirst()
                        .orElseThrow();

                guardados.setValue(entrada);

            } catch (Exception e) {
                throw new RuntimeException(e);
            }
        });

        // Cargar el análisis.
        robot.clickOn("Cargar");

        esperarResultado(robot, "SUMA");

        // Comprobar que se recuperaron los parámetros originales.
        robot.interact(() -> {
            try {
                ComboBox<Campo> medida =
                    obtenerCampo("medida", ComboBox.class);

                ComboBox<Campo> grupo =
                    obtenerCampo("grupo", ComboBox.class);

                ComboBox<Funcion> funcion =
                    obtenerCampo("funcion", ComboBox.class);

                assertEquals("Edad", medida.getValue().nombre());
                assertEquals("Nombre", grupo.getValue().nombre());
                assertEquals(Funcion.SUMA, funcion.getValue());

            } catch (Exception e) {
                throw new RuntimeException(e);
            }
        });
    }

    // TEST 5: Eliminación de un análisis guardado.

    @Test
    void dashboardEliminaUnAnalisisGuardado(FxRobot robot) throws Exception {

        Usuario usuario = Sesion.usuario();
        String nombreAnalisis = "Analisis para eliminar";

        // Obtener el campo Edad.
        Campo edad = Db.con(c ->
            ConjuntoRepo.campos(c, usuario.idEmpresa(), idConjunto, true).stream()
                .filter(campo -> campo.nombre().equals("Edad"))
                .findFirst()
                .orElseThrow()
        );

        String parametrosJson =
            "{\"idMedida\":" + edad.id()
            + ",\"idGrupo\":null"
            + ",\"periodo\":\"MES\""
            + ",\"funcion\":\"SUMA\"}";

        // Crear un análisis de prueba.
        Db.tx(c -> {
            AnalisisRepo.guardar(
                c,
                usuario.idEmpresa(),
                usuario.id(),
                idConjunto,
                nombreAnalisis,
                "[]",
                parametrosJson
            );

            return null;
        });

        // Actualizar la lista del Dashboard.
        robot.interact(() -> dashboard.refrescar());

        // Comprobar que aparece en la lista.
        robot.interact(() -> {
            try {
                ComboBox<AnalisisRepo.Entrada> guardados =
                    obtenerCampo("guardados", ComboBox.class);

                assertTrue(
                    guardados.getItems().stream()
                        .anyMatch(e -> e.nombre().equals(nombreAnalisis)),
                    "El análisis debería aparecer en la lista"
                );

            } catch (Exception e) {
                throw new RuntimeException(e);
            }
        });

        // Eliminar el análisis.
        Db.tx(c -> {
            List<AnalisisRepo.Entrada> entradas =
                AnalisisRepo.listar(c, usuario.idEmpresa(), idConjunto);

            AnalisisRepo.Entrada entrada = entradas.stream()
                .filter(e -> e.nombre().equals(nombreAnalisis))
                .findFirst()
                .orElseThrow();

            AnalisisRepo.eliminar(c, usuario.idEmpresa(), entrada.id());

            return null;
        });

        // Actualizar nuevamente la lista.
        robot.interact(() -> dashboard.refrescar());

        // Comprobar que ya no aparece.
        robot.interact(() -> {
            try {
                ComboBox<AnalisisRepo.Entrada> guardados =
                    obtenerCampo("guardados", ComboBox.class);

                assertFalse(
                    guardados.getItems().stream()
                        .anyMatch(e -> e.nombre().equals(nombreAnalisis)),
                    "El análisis eliminado no debería aparecer en la lista"
                );

            } catch (Exception e) {
                throw new RuntimeException(e);
            }
        });
    }

    // MÉTODOS AUXILIARES.

    private void esperarResultado(FxRobot robot, String funcionEsperada)
            throws Exception {

        long limite = System.nanoTime()
            + TimeUnit.SECONDS.toNanos(10);

        while (System.nanoTime() < limite) {

            AtomicReference<String> funcionActual =
                new AtomicReference<>();

            robot.interact(() -> {
                try {
                    Object parametros =
                        obtenerCampo("ultimosParametros", Object.class);

                    if (parametros != null) {
                        funcionActual.set(
                            parametros.getClass()
                                .getMethod("funcion")
                                .invoke(parametros)
                                .toString()
                        );
                    }

                } catch (Exception e) {
                    throw new RuntimeException(e);
                }
            });

            if (funcionEsperada.equals(funcionActual.get())) {
                return;
            }

            try {
                Thread.sleep(50);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                throw new RuntimeException(e);
            }
        }

        fail("El Dashboard no terminó el cálculo de " + funcionEsperada);
    }

    private String valorKpi(FxRobot robot, String titulo) {

        AtomicReference<String> resultado =
            new AtomicReference<>();

        robot.interact(() -> {
            try {
                FlowPane kpis =
                    obtenerCampo("kpis", FlowPane.class);

                for (Node nodo : kpis.getChildren()) {
                    if (nodo instanceof VBox caja) {
                        Label nombre =
                            (Label) caja.getChildren().get(0);

                        Label valor =
                            (Label) caja.getChildren().get(1);

                        if (nombre.getText().equals(titulo)) {
                            resultado.set(valor.getText());
                            break;
                        }
                    }
                }

            } catch (Exception e) {
                throw new RuntimeException(e);
            }
        });

        assertNotNull(
            resultado.get(),
            "No se encontró el indicador " + titulo
        );

        return resultado.get();
    }

    private <T> T obtenerCampo(String nombre, Class<T> tipo)
            throws Exception {

        Field campo =
            DashboardView.class.getDeclaredField(nombre);

        campo.setAccessible(true);

        return tipo.cast(campo.get(dashboard));
    }
}