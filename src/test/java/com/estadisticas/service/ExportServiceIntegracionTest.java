
package com.estadisticas.service;

import com.estadisticas.db.Db;
import com.estadisticas.model.Sesion;

import org.apache.pdfbox.Loader;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.text.PDFTextStripper;
import org.apache.poi.ss.usermodel.Workbook;
import org.apache.poi.ss.usermodel.WorkbookFactory;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.PreparedStatement;
import java.sql.ResultSet;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

class ExportServiceIntegracionTest {

    @TempDir
    Path carpetaTemporal;

    private ExportService.Datos datos;

    @BeforeEach
    void preparar() {
        Sesion.cerrar();

        Db.iniciar(carpetaTemporal.resolve("exportacion.db"));

        AuthService.crearEmpresaConAdmin(
            "Empresa de prueba",
            "20000000001",
            "ARS",
            "Administrador",
            "admin@prueba.com",
            "Prueba123".toCharArray()
        );

        AuthService.login(
            "20000000001",
            "admin@prueba.com",
            "Prueba123".toCharArray()
        );

        datos = new ExportService.Datos(
            "Informe de empleados",
            List.of("Conjunto: Empleados", "Medida: Edad"),
            List.of("Nombre", "Edad", "Comentario"),
            List.of(
                List.of("Ana; López", 25, "Dijo \"hola\""),
                List.of("Luis", 35, "Empleado activo"),
                List.of("Marta", 45, "Empleado activo")
            ),
            List.of(),
            List.of()
        );
    }

    @AfterEach
    void cerrarSesion() {
        Sesion.cerrar();
    }

    @Test
    void exportarCsvConservaContenidoYFormato() throws Exception {
        Path destino = carpetaTemporal.resolve("empleados.csv");

        ExportService.exportar(
            destino,
            ExportService.Formato.CSV,
            datos
        );

        assertTrue(Files.exists(destino));
        assertTrue(Files.size(destino) > 0);

        byte[] contenido = Files.readAllBytes(destino);

        // Verifica el BOM UTF-8.
        assertEquals(0xEF, contenido[0] & 0xFF);
        assertEquals(0xBB, contenido[1] & 0xFF);
        assertEquals(0xBF, contenido[2] & 0xFF);

        String csv = Files.readString(destino, StandardCharsets.UTF_8);

        assertTrue(csv.contains("Informe de empleados"));
        assertTrue(csv.contains("Nombre;Edad;Comentario"));
        assertTrue(csv.contains("\"Ana; López\""));
        assertTrue(csv.contains("\"Dijo \"\"hola\"\"\""));
        assertTrue(csv.contains("Luis;35;Empleado activo"));

        verificarInforme("CSV", destino);
    }

    
@Test
void exportarExcelGeneraLibroConDatosCorrectos() throws Exception {
    Path destino = carpetaTemporal.resolve("empleados.xlsx");

    ExportService.exportar(
        destino,
        ExportService.Formato.XLSX,
        datos
    );

    assertTrue(Files.exists(destino));
    assertTrue(Files.size(destino) > 0);

    try (Workbook wb = WorkbookFactory.create(destino.toFile())) {
        var hoja = wb.getSheet("Datos");

        assertNotNull(hoja);

        assertEquals(
            "Informe de empleados",
            hoja.getRow(0).getCell(0).getStringCellValue()
        );

        // Encabezados: fila 5 (índice 5).
        assertEquals(
            "Nombre",
            hoja.getRow(5).getCell(0).getStringCellValue()
        );

        assertEquals(
            "Edad",
            hoja.getRow(5).getCell(1).getStringCellValue()
        );

        // Primera fila de datos: fila 6 (índice 6).
        assertEquals(
            "Ana; López",
            hoja.getRow(6).getCell(0).getStringCellValue()
        );

        assertEquals(
            25.0,
            hoja.getRow(6).getCell(1).getNumericCellValue(),
            0.001
        );

        assertEquals(
            "Dijo \"hola\"",
            hoja.getRow(6).getCell(2).getStringCellValue()
        );

        assertEquals(8, hoja.getLastRowNum());
    }

    verificarInforme("XLSX", destino);
}


    @Test
    void exportarPdfGeneraDocumentoConContenido() throws Exception {
        Path destino = carpetaTemporal.resolve("empleados.pdf");

        ExportService.exportar(
            destino,
            ExportService.Formato.PDF,
            datos
        );

        assertTrue(Files.exists(destino));
        assertTrue(Files.size(destino) > 0);

        try (PDDocument documento = Loader.loadPDF(destino.toFile())) {
            assertFalse(documento.isEncrypted());
            assertTrue(documento.getNumberOfPages() >= 1);

            String contenido = new PDFTextStripper().getText(documento);

            assertTrue(contenido.contains("Informe de empleados"));
            assertTrue(contenido.contains("Conjunto: Empleados"));
            assertTrue(contenido.contains("Nombre"));
            assertTrue(contenido.contains("Ana; López"));
            assertTrue(contenido.contains("Luis"));
            assertTrue(contenido.contains("Marta"));
        }

        verificarInforme("PDF", destino);
    }

    @Test
    void registrarExportacionFallidaSinGenerarArchivo() {
        Path carpetaInexistente =
            carpetaTemporal.resolve("carpeta_que_no_existe");

        Path destino = carpetaInexistente.resolve("informe.csv");

        assertThrows(
            com.estadisticas.util.AppException.class,
            () -> ExportService.exportar(
                destino,
                ExportService.Formato.CSV,
                datos
            )
        );

        assertFalse(Files.exists(destino));
        assertFalse(
            Files.exists(destino.resolveSibling("informe.csv.tmp"))
        );

        verificarInformeError("CSV", destino);
    }

    private void verificarInforme(String formato, Path destino) {
        Db.con(c -> {
            try (PreparedStatement ps = c.prepareStatement(
                "SELECT formato, estado, ruta_archivo "
                + "FROM informe WHERE nombre=? ORDER BY id_informe DESC LIMIT 1"
            )) {
                ps.setString(1, datos.titulo());

                try (ResultSet rs = ps.executeQuery()) {
                    assertTrue(rs.next());

                    assertEquals(formato, rs.getString("formato"));
                    assertEquals("COMPLETADO", rs.getString("estado"));
                    assertEquals(
                        destino.toString(),
                        rs.getString("ruta_archivo")
                    );
                }
            }

            return null;
        });
    }

    private void verificarInformeError(String formato, Path destino) {
        Db.con(c -> {
            try (PreparedStatement ps = c.prepareStatement(
                "SELECT formato, estado, ruta_archivo "
                + "FROM informe WHERE nombre=? ORDER BY id_informe DESC LIMIT 1"
            )) {
                ps.setString(1, datos.titulo());

                try (ResultSet rs = ps.executeQuery()) {
                    assertTrue(rs.next());

                    assertEquals(formato, rs.getString("formato"));
                    assertEquals("ERROR", rs.getString("estado"));
                    assertEquals(
                        destino.toString(),
                        rs.getString("ruta_archivo")
                    );
                }
            }

            return null;
        });
    }
}
