
package com.estadisticas.service;

import com.estadisticas.db.Db;
import com.estadisticas.model.*;
import com.estadisticas.repo.ConjuntoRepo;
import com.estadisticas.repo.ImportacionRepo;
import com.estadisticas.repo.RegistroRepo;
import com.estadisticas.util.AppException;
import com.estadisticas.util.Conversor;
import org.apache.poi.ss.usermodel.*;

import java.io.IOException;
import java.math.BigDecimal;
import java.nio.ByteBuffer;
import java.nio.charset.*;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.*;
import java.util.stream.Collectors;
import java.util.function.Function;

/** Importacion de CSV y Excel con vista previa, validacion y resultado informado (RF-04). */
public final class ImportService {
    private ImportService() {}

    public record Tabla(List<String> encabezados, List<List<String>> filas) {}
    public record ErrorFila(int fila, String motivo) {}

    public enum Politica {
        OMITIR_ERRONEAS("Importar las filas validas y rechazar las erroneas"),
        CANCELAR_SI_HAY_ERRORES("No importar nada si hay alguna fila erronea");

        public final String texto;

        Politica(String t) {
            texto = t;
        }

        @Override
        public String toString() {
            return texto;
        }
    }

    public record Previa(
            Conjunto conjunto,
            int leidas,
            int vacias,
            List<Map<Campo, Object>> validas,
            List<ErrorFila> errores,
            Politica politica) {}

    public record Resultado(int importadas, int rechazadas, String mensaje) {}

    // ---- lectura de archivos ------------------------------------------------

    public static String formato(Path archivo) {
        String n = archivo.getFileName().toString().toLowerCase(Locale.ROOT);

        if (n.endsWith(".csv") || n.endsWith(".txt")) return "CSV";
        if (n.endsWith(".xlsx") || n.endsWith(".xlsm") || n.endsWith(".xls")) return "XLSX";

        throw new AppException("Formato no soportado. Use archivos CSV o Excel (.xlsx).");
    }

    public static List<String> hojas(Path archivo) {
        if (!formato(archivo).equals("XLSX")) return List.of();

        try (Workbook wb = WorkbookFactory.create(archivo.toFile(), null, true)) {
            List<String> r = new ArrayList<>();

            for (int i = 0; i < wb.getNumberOfSheets(); i++) {
                r.add(wb.getSheetName(i));
            }

            return r;
        } catch (IOException | RuntimeException e) {
            throw new AppException("No se pudo abrir el archivo Excel: " + e.getMessage(), e);
        }
    }

    public static Tabla leer(Path archivo, String hoja) {
        Sesion.exigir(Permiso.IMPORTAR);

        try {
            Tabla t = formato(archivo).equals("CSV")
                    ? leerCsv(archivo)
                    : leerExcel(archivo, hoja);

            if (t.encabezados().isEmpty()) {
                throw new AppException("El archivo no tiene encabezados.");
            }

            return t;
        } catch (IOException | RuntimeException e) {
            if (e instanceof AppException ae) throw ae;
            throw new AppException("No se pudo leer el archivo: " + e.getMessage(), e);
        }
    }

    static Tabla leerCsv(Path p) throws IOException {
        byte[] b = Files.readAllBytes(p);
        String t;

        try {
            t = StandardCharsets.UTF_8.newDecoder()
                    .onMalformedInput(CodingErrorAction.REPORT)
                    .onUnmappableCharacter(CodingErrorAction.REPORT)
                    .decode(ByteBuffer.wrap(b))
                    .toString();
        } catch (CharacterCodingException e) {
            t = new String(b, Charset.forName("windows-1252"));
        }

        if (t.startsWith("\uFEFF")) {
            t = t.substring(1);
        }

        return aTabla(parsearCsv(t));
    }

    static List<List<String>> parsearCsv(String t) {
        int fin = t.indexOf('\n');
        String primera = fin < 0 ? t : t.substring(0, fin);

        char d = ',';
        int max = -1;

        for (char cand : new char[]{',', ';', '\t', '|'}) {
            int n = (int) primera.chars().filter(ch -> ch == cand).count();

            if (n > max) {
                max = n;
                d = cand;
            }
        }

        List<List<String>> filas = new ArrayList<>();
        List<String> fila = new ArrayList<>();
        StringBuilder sb = new StringBuilder();
        boolean comillas = false;

        for (int i = 0; i < t.length(); i++) {
            char ch = t.charAt(i);

            if (comillas) {
                if (ch == '"') {
                    if (i + 1 < t.length() && t.charAt(i + 1) == '"') {
                        sb.append('"');
                        i++;
                    } else {
                        comillas = false;
                    }
                } else {
                    sb.append(ch);
                }
            } else if (ch == '"') {
                comillas = true;
            } else if (ch == d) {
                fila.add(sb.toString());
                sb.setLength(0);
            } else if (ch == '\n' || ch == '\r') {
                if (ch == '\r' && i + 1 < t.length() && t.charAt(i + 1) == '\n') {
                    i++;
                }

                fila.add(sb.toString());
                sb.setLength(0);
                filas.add(fila);
                fila = new ArrayList<>();
            } else {
                sb.append(ch);
            }
        }

        if (comillas) {
            throw new AppException("El archivo CSV contiene comillas sin cerrar.");
        }

        if (sb.length() > 0 || !fila.isEmpty()) {
            fila.add(sb.toString());
            filas.add(fila);
        }

        return filas;
    }

    static Tabla leerExcel(Path p, String hoja) throws IOException {
        try (Workbook wb = WorkbookFactory.create(p.toFile(), null, true)) {
            Sheet sh = hoja == null || hoja.isBlank()
                    ? wb.getSheetAt(0)
                    : wb.getSheet(hoja);

            if (sh == null) {
                throw new AppException("La hoja '" + hoja + "' no existe.");
            }

            FormulaEvaluator ev = wb.getCreationHelper().createFormulaEvaluator();
            List<List<String>> filas = new ArrayList<>();

            for (int i = sh.getFirstRowNum(); i <= sh.getLastRowNum(); i++) {
                Row r = sh.getRow(i);
                List<String> f = new ArrayList<>();

                if (r != null) {
                    for (int c = 0; c < r.getLastCellNum(); c++) {
                        f.add(texto(r.getCell(c), ev));
                    }
                }

                filas.add(f);
            }

            return aTabla(filas);
        }
    }

    private static String texto(Cell c, FormulaEvaluator ev) {
        if (c == null) return "";

        try {
            CellType t = c.getCellType();

            if (t == CellType.FORMULA) {
                t = ev.evaluateFormulaCell(c);
            }

            switch (t) {
                case STRING:
                    return c.getStringCellValue();
                case NUMERIC:
                    if (DateUtil.isCellDateFormatted(c)) {
                        return c.getLocalDateTimeCellValue().toLocalDate().toString();
                    }

                    return BigDecimal.valueOf(c.getNumericCellValue())
                            .stripTrailingZeros().toPlainString();
                case BOOLEAN:
                    return String.valueOf(c.getBooleanCellValue());
                default:
                    return "";
            }
        } catch (RuntimeException e) {
            return "";
        }
    }

    private static Tabla aTabla(List<List<String>> filas) {
        int i = 0;

        while (i < filas.size()
                && filas.get(i).stream().allMatch(s -> s == null || s.isBlank())) {
            i++;
        }

        if (i >= filas.size()) {
            return new Tabla(List.of(), List.of());
        }

        List<String> enc = filas.get(i).stream()
                .map(s -> s == null ? "" : s.trim())
                .collect(Collectors.toList());

        return new Tabla(enc, new ArrayList<>(filas.subList(i + 1, filas.size())));
    }

    // ---- validacion: vista previa ------------------------------------------

    /** columna del archivo (indice) -> campo del conjunto. */
    public static Previa previsualizar(
            long idConjunto,
            Tabla tabla,
            Map<Integer, Campo> mapeo,
            Politica politica) {

        Sesion.exigir(Permiso.IMPORTAR);

        if (tabla == null || tabla.encabezados() == null || tabla.filas() == null) {
            throw new AppException("La tabla de importación no es válida.");
        }

        if (mapeo == null || mapeo.isEmpty()) {
            throw new AppException("Debe asociar al menos una columna con un campo.");
        }

        if (politica == null) {
            throw new AppException("Debe seleccionar una política de importación.");
        }

        return Db.con(c -> {
            Conjunto cj = ConjuntoRepo.obtener(c, Sesion.idEmpresa(), idConjunto);

            if (cj == null) {
                throw new AppException("Conjunto inexistente.");
            }

            if (cj.archivado()) {
                throw new AppException("El conjunto esta archivado.");
            }

            List<Campo> activos = ConjuntoRepo.campos(
                    c, Sesion.idEmpresa(), idConjunto, true);

            Set<Long> idsActivos = activos.stream()
                    .map(Campo::id)
                    .collect(Collectors.toSet());

            Set<Long> mapeados = new HashSet<>();

            for (Map.Entry<Integer, Campo> e : mapeo.entrySet()) {
                Integer columna = e.getKey();
                Campo campo = e.getValue();

                if (columna == null || columna < 0
                        || columna >= tabla.encabezados().size()) {
                    throw new AppException("El mapeo contiene una columna inexistente.");
                }

                if (campo == null || !idsActivos.contains(campo.id())) {
                    throw new AppException(
                            "Uno de los campos seleccionados no pertenece al conjunto o está inactivo.");
                }

                mapeados.add(campo.id());
            }

            if (mapeo.size() != mapeados.size()) {
                throw new AppException(
                        "Un mismo campo esta asociado a mas de una columna.");
            }

            for (Campo k : activos) {
                if (k.obligatorio() && !mapeados.contains(k.id())) {
                    throw new AppException(
                            "El campo obligatorio '" + k.nombre()
                                    + "' no esta asociado a ninguna columna.");
                }
            }

            Map<Long, Set<Object>> vistos = new HashMap<>();

            for (Campo k : mapeo.values()) {
                if (k.unico()) {
                    vistos.put(
                            k.id(),
                            new HashSet<>(RegistroRepo.valoresExistentes(
                                    c, Sesion.idEmpresa(), k))
                    );
                }
            }

            List<Map<Campo, Object>> validas = new ArrayList<>();
            List<ErrorFila> errores = new ArrayList<>();
            Map<String, Integer> claves = new HashMap<>();

            int vacias = 0;
            List<Map.Entry<Integer, Campo>> cols =
                    new ArrayList<>(mapeo.entrySet());

            cols.sort(Map.Entry.comparingByKey());

            for (int i = 0; i < tabla.filas().size(); i++) {
                List<String> row = tabla.filas().get(i);

                if (row == null) {
                    errores.add(new ErrorFila(i + 2, "La fila contiene datos inválidos."));
                    continue;
                }

                int nroFila = i + 2;

                if (row.stream().allMatch(s -> s == null || s.isBlank())) {
                    vacias++;
                    continue;
                }

                Map<Campo, Object> valores = new LinkedHashMap<>();
                List<String> errs = new ArrayList<>();

                for (Map.Entry<Integer, Campo> e : cols) {
                    Campo k = e.getValue();

                    String crudo = e.getKey() < row.size()
                            ? row.get(e.getKey())
                            : null;

                    try {
                        Object v = Conversor.parsear(k.tipo(), crudo);

                        if (v == null && k.obligatorio()) {
                            errs.add(k.nombre() + ": campo obligatorio vacio");
                        }

                        valores.put(k, v);
                    } catch (AppException ex) {
                        errs.add(k.nombre() + ": " + ex.getMessage());
                    }
                }

                if (errs.isEmpty()) {
                    for (Map.Entry<Campo, Object> e : valores.entrySet()) {
                        Set<Object> s = vistos.get(e.getKey().id());

                        if (s != null && e.getValue() != null
                                && s.contains(e.getValue())) {
                            errs.add(e.getKey().nombre()
                                    + ": valor duplicado '" + e.getValue() + "'");
                        }
                    }
                }

                if (errs.isEmpty()) {
                    String clave = valores.entrySet().stream()
                            .sorted(Comparator.comparingLong(x -> x.getKey().id()))
                            .map(x -> String.valueOf(x.getValue()))
                            .collect(Collectors.joining("\u0001"));

                    Integer previa = claves.putIfAbsent(clave, nroFila);

                    if (previa != null) {
                        errs.add("fila duplicada (identica a la fila " + previa + ")");
                    }
                }

                if (errs.isEmpty()) {
                    for (Map.Entry<Campo, Object> e : valores.entrySet()) {
                        Set<Object> s = vistos.get(e.getKey().id());

                        if (s != null && e.getValue() != null) {
                            s.add(e.getValue());
                        }
                    }

                    validas.add(valores);
                } else {
                    errores.add(new ErrorFila(
                            nroFila, String.join("; ", errs)));
                }
            }

            return new Previa(
                    cj,
                    tabla.filas().size() - vacias,
                    vacias,
                    validas,
                    errores,
                    politica
            );
        });
    }

    // ---- confirmacion / cancelacion ----------------------------------------

    /** Inserta todo en una sola transaccion: nunca quedan cambios parciales (RF-04.07). */
    public static Resultado confirmar(
            Previa p, String archivo, String formato) {

        Sesion.exigir(Permiso.IMPORTAR);

        if (p == null || p.conjunto() == null) {
            throw new AppException("La vista previa de importación no es válida.");
        }

        if (p.validas() == null || p.errores() == null
                || p.politica() == null) {
            throw new AppException("La vista previa contiene información incompleta.");
        }

        long idCj = p.conjunto().id();

        if (p.politica() == Politica.CANCELAR_SI_HAY_ERRORES
                && !p.errores().isEmpty()) {

            Db.con(c -> {
                registrar(c, p, archivo, formato, "CANCELADA", 0);
                return null;
            });

            throw new AppException(
                    "Se detectaron " + p.errores().size()
                            + " filas con errores. Segun la politica elegida "
                            + "no se importo ningun registro.");
        }

        try {
            return Db.tx(c -> {
                Conjunto conjunto = ConjuntoRepo.obtener(
                        c, Sesion.idEmpresa(), idCj);

                if (conjunto == null || conjunto.archivado()) {
                    throw new AppException(
                            "El conjunto ya no existe o está archivado.");
                }

                List<Campo> camposActivos = ConjuntoRepo.campos(
                        c, Sesion.idEmpresa(), idCj, true);

                Map<Long, Campo> camposActuales = camposActivos.stream()
                    .collect(Collectors.toMap(Campo::id, Function.identity()));

                Map<Long, Set<Object>> valoresUnicos = new HashMap<>();

                    for (Campo campo : camposActivos) {
                    if (campo.unico()) {
                    valoresUnicos.put(
                    campo.id(),
                new HashSet<>(RegistroRepo.valoresExistentes(
                        c, Sesion.idEmpresa(), campo))
                    );
                }
            }

                Set<Long> idsActivos = camposActivos.stream()
                        .map(Campo::id)
                        .collect(Collectors.toSet());

                for (Map<Campo, Object> v : p.validas()) {
                    for (Campo campo : v.keySet()) {
                        if (campo == null || !idsActivos.contains(campo.id())) {
                            throw new AppException(
                                    "Uno de los campos de la importación ya no pertenece al conjunto o está inactivo.");
                        }
                    }
                }

                for (Map<Campo, Object> fila : p.validas()) {
    Map<Campo, Object> valoresActuales = new LinkedHashMap<>();

    for (Map.Entry<Campo, Object> entrada : fila.entrySet()) {
        Campo recibido = entrada.getKey();

        if (recibido == null) {
            throw new AppException(
                    "La importación contiene un campo inválido."
            );
        }

        Campo actual = camposActuales.get(recibido.id());

        if (actual == null) {
            throw new AppException(
                    "Uno de los campos ya no existe o no está activo."
            );
        }

        if (valoresActuales.containsKey(actual)) {
            throw new AppException(
                    "La importación contiene un campo duplicado."
            );
        }

        Object valor = entrada.getValue();
        Set<Object> existentes = valoresUnicos.get(actual.id());

        if (existentes != null
                && valor != null
                && !existentes.add(valor)) {
            throw new AppException(
                    "El campo '" + actual.nombre()
                    + "' contiene un valor duplicado: '" + valor + "'."
            );
        }

        valoresActuales.put(actual, valor);
    }

            RegistroRepo.insertar(
            c,
            Sesion.idEmpresa(),
            idCj,
            Sesion.usuario().id(),
            valoresActuales
            );
        }

                registrar(
                    c, p, archivo, formato, "CONFIRMADA", p.validas().size());

                return new Resultado(
                        p.validas().size(),
                        p.errores().size(),
                        "Importación completada."
                );
            });

       } catch (RuntimeException e) {
            try {
                Db.con(c -> {
                    registrar(c, p, archivo, formato, "ERROR", 0);
                    return null;
                });
            } catch (RuntimeException errorRegistro) {
                e.addSuppressed(errorRegistro);
            } 

            throw e;
        }
    }
    public static void cancelar(
            Previa p, String archivo, String formato) {

        Sesion.exigir(Permiso.IMPORTAR);

        if (p == null || p.conjunto() == null || p.errores() == null) {
            throw new AppException("La vista previa de importación no es válida.");
        }

        Db.con(c -> {
            registrar(c, p, archivo, formato, "CANCELADA", 0);
            return null;
        });
    }

    public static List<ImportacionRepo.Entrada> historial(long idConjunto) {
        Sesion.exigir(Permiso.CONSULTAR);

        return Db.con(c ->
                ImportacionRepo.listar(c, Sesion.idEmpresa(), idConjunto));
    }

    private static void registrar(
            java.sql.Connection c,
            Previa p,
            String archivo,
            String formato,
            String estado,
            int importadas) throws java.sql.SQLException {

        String detalle = p.errores().stream()
                .limit(200)
                .map(e -> "Fila " + e.fila() + ": " + e.motivo())
                .collect(Collectors.joining("\n"));

        ImportacionRepo.registrar(
                c,
                Sesion.idEmpresa(),
                p.conjunto().id(),
                Sesion.usuario().id(),
                archivo,
                formato,
                estado,
                p.leidas(),
                importadas,
                p.errores().size(),
                detalle.isEmpty() ? null : detalle
        );
    }
}
