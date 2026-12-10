package com.estadisticas.service;

import com.estadisticas.db.Db;
import com.estadisticas.model.Permiso;
import com.estadisticas.model.Sesion;
import com.estadisticas.util.AppException;
import com.estadisticas.util.Conversor;
import com.google.gson.Gson;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.pdmodel.PDPageContentStream;
import org.apache.pdfbox.pdmodel.common.PDRectangle;
import org.apache.pdfbox.pdmodel.font.PDType1Font;
import org.apache.pdfbox.pdmodel.font.Standard14Fonts;
import org.apache.poi.ss.usermodel.*;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;

import java.awt.Color;
import java.io.IOException;
import java.io.OutputStream;
import java.io.Writer;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/** Exportacion a CSV, Excel y PDF (RF-08). El archivo se escribe en un temporal y solo se publica si termino bien. */
public final class ExportService {
    private ExportService() {}

    public enum Formato { CSV, XLSX, PDF }

    /** filas: valores String o Number. El grafico es opcional (barras). */
    public record Datos(String titulo, List<String> parametros, List<String> encabezados, List<List<Object>> filas,
                        List<String> etiquetasGrafico, List<Double> valoresGrafico) {}

    public static void exportar(Path destino, Formato formato, Datos d) {
    Sesion.exigir(Permiso.EXPORTAR);

    if (destino == null || destino.getFileName() == null) {
        throw new AppException("El destino de exportación no es válido.");
    }

    if (formato == null) {
        throw new AppException("Debe seleccionar un formato de exportación.");
    }

    validarDatos(d);

    Path tmp = destino.resolveSibling(destino.getFileName() + ".tmp");

    try {
        switch (formato) {
            case CSV -> csv(tmp, d);
            case XLSX -> xlsx(tmp, d);
            case PDF -> pdf(tmp, d);
        }

        Files.move(tmp, destino, StandardCopyOption.REPLACE_EXISTING);
        registrar(d, formato, destino, "COMPLETADO");

    } catch (IOException | RuntimeException e) {
        try {
            Files.deleteIfExists(tmp);
        } catch (IOException errorLimpieza) {
            e.addSuppressed(errorLimpieza);
        }

        try {
            registrar(d, formato, destino, "ERROR");
        } catch (RuntimeException errorRegistro) {
            e.addSuppressed(errorRegistro);
        }

        throw new AppException(
                "La exportación falló: " + e.getMessage(), e
        );
    }
}

private static void validarDatos(Datos d) {
    if (d == null) {
        throw new AppException("No hay datos para exportar.");
    }

    if (d.titulo() == null || d.titulo().isBlank()) {
        throw new AppException("El título del informe es obligatorio.");
    }

    if (d.parametros() == null
            || d.encabezados() == null
            || d.filas() == null) {
        throw new AppException("La información del informe está incompleta.");
    }

    for (List<Object> fila : d.filas()) {
        if (fila == null || fila.size() != d.encabezados().size()) {
            throw new AppException(
                    "Las filas del informe no coinciden con sus encabezados."
            );
        }
    }

    if (d.etiquetasGrafico() != null
            && !d.etiquetasGrafico().isEmpty()) {

        if (d.valoresGrafico() == null
                || d.valoresGrafico().size() != d.etiquetasGrafico().size()) {
            throw new AppException(
                    "Los datos del gráfico están incompletos o desparejos."
            );
        }
    }
}

    private static void registrar(Datos d, Formato f, Path destino, String estado) {
        Db.con(c -> {
            try (var ps = c.prepareStatement("INSERT INTO informe(id_empresa,id_usuario,nombre,formato,parametros_json,ruta_archivo,estado) VALUES(?,?,?,?,?,?,?)")) {
                ps.setLong(1, Sesion.idEmpresa()); ps.setLong(2, Sesion.usuario().id());
                ps.setString(3, d.titulo()); ps.setString(4, f.name());
                ps.setString(5, new Gson().toJson(d.parametros())); ps.setString(6, destino.toString());
                ps.setString(7, estado);
                ps.executeUpdate();
            }
            Auditor.log(c, "EXPORTAR", "informe", f.name(), Map.of("titulo", d.titulo(), "estado", estado));
            return null;
        });
    }

    // ---- CSV (separador ';' y UTF-8 con BOM para que Excel en espanol lo abra bien) -------------------------

    private static void csv(Path p, Datos d) throws IOException {
    try (Writer w = Files.newBufferedWriter(p, StandardCharsets.UTF_8)) {
        w.write('\uFEFF');
        w.write("# " + esc(d.titulo()) + "\r\n");
        w.write("# Generado: " + ahora() + "\r\n");

        for (String s : d.parametros()) {
            w.write("# " + esc(s) + "\r\n");
        }

        List<String> encabezados = new ArrayList<>();

        for (String encabezado : d.encabezados()) {
            encabezados.add(esc(encabezado));
        }

        w.write(String.join(";", encabezados) + "\r\n");

        for (List<Object> fila : d.filas()) {
            List<String> celdas = new ArrayList<>();

            for (Object valor : fila) {
                celdas.add(esc(texto(valor)));
            }

            w.write(String.join(";", celdas) + "\r\n");
        }
    }
}

    private static String esc(String s) {
    if (s == null) {
        return "";
    }

    boolean necesitaComillas = s.contains(";")
            || s.contains("\"")
            || s.contains("\n")
            || s.contains("\r");

    if (!necesitaComillas) {
        return s;
    }

    return "\"" + s.replace("\"", "\"\"") + "\"";
}

    // ---- Excel ---------------------------------------------------------------------------------------------------

    private static void xlsx(Path p, Datos d) throws IOException {
        try (Workbook wb = new XSSFWorkbook(); OutputStream out = Files.newOutputStream(p)) {
            Sheet sh = wb.createSheet("Datos");
            CellStyle neg = wb.createCellStyle();
            Font fuente = wb.createFont();
            fuente.setBold(true);
            neg.setFont(fuente);
            int r = 0;
            sh.createRow(r++).createCell(0).setCellValue(d.titulo());
            sh.getRow(0).getCell(0).setCellStyle(neg);
            sh.createRow(r++).createCell(0).setCellValue("Generado: " + ahora());
            for (String s : d.parametros()) sh.createRow(r++).createCell(0).setCellValue(s);
            r++;
            Row h = sh.createRow(r++);
            for (int i = 0; i < d.encabezados().size(); i++) {
                Cell c = h.createCell(i);
                c.setCellValue(d.encabezados().get(i));
                c.setCellStyle(neg);
            }
            for (List<Object> f : d.filas()) {
                Row row = sh.createRow(r++);
                for (int i = 0; i < f.size(); i++) {
                    Object o = f.get(i);
                    if (o instanceof Number n) row.createCell(i).setCellValue(n.doubleValue());
                    else if (o != null) row.createCell(i).setCellValue(String.valueOf(o));
                }
            }
            for (int i = 0; i < d.encabezados().size(); i++) sh.autoSizeColumn(i);
            wb.write(out);
        }
    }

    // ---- PDF -------------------------------------------------------------------------------------------------------

    private static final float M = 40, LINEA = 13;

    private static void pdf(Path p, Datos d) throws IOException {
    try (PDDocument doc = new PDDocument()) {
        PDRectangle tam = new PDRectangle(
                PDRectangle.A4.getHeight(),
                PDRectangle.A4.getWidth()
        );

        PDPage pag = new PDPage(tam);
        doc.addPage(pag);

        PDPageContentStream cs = new PDPageContentStream(doc, pag);

        try {
            float y = tam.getHeight() - M;

            y = texto(cs, d.titulo(), M, y,
                    new PDType1Font(Standard14Fonts.FontName.HELVETICA_BOLD), 16) - 4;

            y = texto(cs, "Generado: " + ahora(), M, y,
                    new PDType1Font(Standard14Fonts.FontName.HELVETICA), 9);

            for (String s : d.parametros()) {
                y = texto(cs, s, M, y,
                        new PDType1Font(Standard14Fonts.FontName.HELVETICA), 9);
            }

            y -= 8;

            if (d.etiquetasGrafico() != null
                    && !d.etiquetasGrafico().isEmpty()) {
                y = grafico(cs, d, y, tam.getWidth() - 2 * M);
                y -= 10;
            }

            int n = Math.max(1, d.encabezados().size());
            float ancho = (tam.getWidth() - 2 * M) / n;

            y = fila(cs, d.encabezados(), y, ancho,
                    new PDType1Font(Standard14Fonts.FontName.HELVETICA_BOLD));

            for (List<Object> f : d.filas()) {
                if (y < M + LINEA) {
                    cs.close();
                    cs = null;

                    pag = new PDPage(tam);
                    doc.addPage(pag);

                    cs = new PDPageContentStream(doc, pag);
                    y = tam.getHeight() - M;

                    y = fila(cs, d.encabezados(), y, ancho,
                            new PDType1Font(Standard14Fonts.FontName.HELVETICA_BOLD));
                }

                List<String> cel = new ArrayList<>();

                for (Object o : f) {
                    cel.add(texto(o));
                }

                y = fila(cs, cel, y, ancho,
                        new PDType1Font(Standard14Fonts.FontName.HELVETICA));
            }

        } finally {
            if (cs != null) {
                cs.close();
            }
        }

        doc.save(p.toFile());
    }
}

    private static float grafico(PDPageContentStream cs, Datos d, float y, float anchoTotal) throws IOException {
        int n = Math.min(12, d.etiquetasGrafico().size());
        double max = 0;
        for (int i = 0; i < n; i++) {
        Double v = d.valoresGrafico().get(i);

        if (v != null && Double.isFinite(v)) {
        max = Math.max(max, Math.abs(v));
        }
    }
        if (max == 0) max = 1;
        float alto = 110, paso = anchoTotal / n, base = y - alto - 14;
        for (int i = 0; i < n; i++) {
            Double v = d.valoresGrafico().get(i);

        if (v != null && !Double.isFinite(v)) {
            v = null;
        }

        float h = v == null ? 0 : (float) (Math.abs(v) / max * alto);
            cs.setNonStrokingColor(new Color(40, 90, 160));
            cs.addRect(M + i * paso + 4, base, paso - 8, h);
            cs.fill();
            cs.setNonStrokingColor(Color.BLACK);
            texto(cs, recortar(d.etiquetasGrafico().get(i), (int) (paso / 4.5)), M + i * paso + 4, base - 10, new PDType1Font(Standard14Fonts.FontName.HELVETICA), 7);
            texto(cs, v == null ? "-" : Conversor.numero(v), M + i * paso + 4, base + h + 9, new PDType1Font(Standard14Fonts.FontName.HELVETICA), 7);
        }
        return base - 14;
    }

    private static float fila(PDPageContentStream cs, List<String> celdas, float y, float ancho,
                              PDType1Font fuente) throws IOException {
        for (int i = 0; i < celdas.size(); i++)
            texto(cs, recortar(celdas.get(i), (int) (ancho / 4.6)), M + i * ancho, y, fuente, 8);
        return y - LINEA;
    }

    private static float texto(PDPageContentStream cs, String s, float x, float y, PDType1Font f, float tam) throws IOException {
        cs.beginText();
        cs.setFont(f, tam);
        cs.newLineAtOffset(x, y);
        cs.showText(limpiar(s));
        cs.endText();
        return y - (tam + 4);
    }

    /** Helvetica (WinAnsi) no admite todos los caracteres Unicode. */
    private static String limpiar(String s) {
    StringBuilder sb = new StringBuilder();

    for (char c : (s == null ? "" : s).toCharArray()) {
        if (c == '\t') {
            sb.append(' ');
        } else if (c >= 32 && c <= 126 || c >= 160 && c <= 255) {
            sb.append(c);
        } else {
            sb.append('?');
        }
    }

    return sb.toString();
    }

    private static String recortar(String s, int max) {
        if (s == null) return "";
        return s.length() <= max ? s : s.substring(0, Math.max(1, max - 1)) + "~";
    }

    private static String texto(Object o) {
        if (o == null) return "";
        if (o instanceof Double dd) return Conversor.numero(dd);
        return String.valueOf(o);
    }

    private static String ahora() {
        return LocalDateTime.now().format(DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm"));
    }
}
