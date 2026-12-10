package com.estadisticas.service;

import com.estadisticas.util.AppException;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.io.OutputStream;
import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class ImportServiceTest {

    @TempDir 
    Path carpeta;

    @Test 
    void csvConPuntoYComaYComillas() {
        List<List<String>> f = ImportService.parsearCsv(
            "a;b;c\n1;\"x;y\";\"di\"\"jo\"\r\n2;;3"
        );

        assertEquals(List.of("a", "b", "c"), f.get(0));
        assertEquals(List.of("1", "x;y", "di\"jo"), f.get(1));
        assertEquals(List.of("2", "", "3"), f.get(2));
    }

    @Test 
    void reconoceFormatosCsvYTexto() {
        assertEquals("CSV", ImportService.formato(Path.of("datos.csv")));
        assertEquals("CSV", ImportService.formato(Path.of("datos.txt")));
    }

    @Test 
    void reconoceFormatosExcel() {
        assertEquals("XLSX", ImportService.formato(Path.of("datos.xlsx")));
        assertEquals("CSV", ImportService.formato(Path.of("datos.txt")));
        assertEquals("XLSX", ImportService.formato(Path.of("datos.xls")));
    }

    @Test 
    void rechazaFormatosNoAdmitidos() {
        assertThrows(
            AppException.class,
        () -> ImportService.formato(Path.of("datos.pdf")));

        assertThrows(
            AppException.class,
        () -> ImportService.formato(Path.of("datos.json")));
    }

    @Test 
    void leeCsvEnUtf8ConBOM() throws IOException {
        Path archivo = carpeta.resolve("ventas.csv");

        String contenido = "\uFEFFProducto;Cantidad\n"
        + "Teclado;5\n"
        + "Mouse;3";

        Files.writeString(archivo, contenido, StandardCharsets.UTF_8);

        ImportService.Tabla tabla = ImportService.leerCsv(archivo);

        assertEquals(List.of("Producto", "Cantidad"), tabla.encabezados());
        assertEquals(2, tabla.filas().size());
        assertEquals(List.of("Teclado", "5"), tabla.filas().get(0));
        assertEquals(List.of("Mouse", "3"), tabla.filas().get(1));
    }

     @Test
    void leeCsvConCodificacionWindows1252() throws IOException {
        Path archivo = carpeta.resolve("clientes.csv");

        String contenido = "Nombre;Ciudad\n"
                + "José;Córdoba";

        Files.write(
                archivo,
                contenido.getBytes(Charset.forName("windows-1252"))
        );

        ImportService.Tabla tabla = ImportService.leerCsv(archivo);

        assertEquals(List.of("Nombre", "Ciudad"), tabla.encabezados());
        assertEquals(List.of("José", "Córdoba"), tabla.filas().get(0));
    }

    @Test
    void obtieneLosNombresDeLasHojasExcel() throws IOException {
        Path archivo = crearExcel();

        List<String> hojas = ImportService.hojas(archivo);

        assertEquals(List.of("Ventas", "Clientes"), hojas);
    }

    @Test
    void leeUnaHojaExcelEspecifica() throws IOException {
        Path archivo = crearExcel();

        ImportService.Tabla tabla =
                ImportService.leerExcel(archivo, "Clientes");

        assertEquals(List.of("Nombre", "Edad"), tabla.encabezados());
        assertEquals(1, tabla.filas().size());
        assertEquals(List.of("Ana", "25"), tabla.filas().get(0));
    }

    @Test
    void leeLaPrimeraHojaSiNoSeIndicaUna() throws IOException {
        Path archivo = crearExcel();

        ImportService.Tabla tabla =
                ImportService.leerExcel(archivo, null);

        assertEquals(List.of("Producto", "Cantidad"), tabla.encabezados());
        assertEquals(
                List.of("Teclado", "5"),
                tabla.filas().get(0)
        );
    }

    @Test
    void informaCuandoLaHojaNoExiste() throws IOException {
        Path archivo = crearExcel();

        assertThrows(
                AppException.class,
                () -> ImportService.leerExcel(archivo, "Inexistente")
        );
    }

     private Path crearExcel() throws IOException {
        Path archivo = carpeta.resolve("prueba.xlsx");

        try (XSSFWorkbook workbook = new XSSFWorkbook()) {

            Sheet ventas = workbook.createSheet("Ventas");

            Row encabezadoVentas = ventas.createRow(0);
            encabezadoVentas.createCell(0).setCellValue("Producto");
            encabezadoVentas.createCell(1).setCellValue("Cantidad");

            Row filaVentas = ventas.createRow(1);
            filaVentas.createCell(0).setCellValue("Teclado");
            filaVentas.createCell(1).setCellValue(5);

            Sheet clientes = workbook.createSheet("Clientes");

            Row encabezadoClientes = clientes.createRow(0);
            encabezadoClientes.createCell(0).setCellValue("Nombre");
            encabezadoClientes.createCell(1).setCellValue("Edad");

            Row filaClientes = clientes.createRow(1);
            filaClientes.createCell(0).setCellValue("Ana");
            filaClientes.createCell(1).setCellValue(25);

            try (OutputStream salida = Files.newOutputStream(archivo)) {
                workbook.write(salida);
            }
        }

        return archivo;
    }
}