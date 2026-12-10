package com.estadisticas.util;

import com.estadisticas.config.Config;
import com.estadisticas.model.TipoDato;

import java.math.BigDecimal;
import java.text.DecimalFormat;
import java.text.DecimalFormatSymbols;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.List;
import java.util.Locale;

/** Convierte texto a valores tipados (y viceversa) segun el tipo del campo. */
public final class Conversor {
    private Conversor() {}

    /** Devuelve null si el texto esta vacio; lanza AppException si es invalido. */
    public static Object parsear(TipoDato tipo, String crudo) {
        if (crudo == null) return null;
        String s = crudo.trim();
        if (s.isEmpty()) return null;
        switch (tipo) {
            case TEXTO: return s;
            case ENTERO: {
                try {
                    BigDecimal bd = new BigDecimal(normalizarNumero(s));
                    return bd.longValueExact();
                } catch (ArithmeticException | NumberFormatException e) {
                    throw new AppException("'" + s + "' no es un numero entero valido.");
                }
            }
            case DECIMAL: {
                try {
                    double valor = Double.parseDouble(normalizarNumero(s));

                    if (!Double.isFinite(valor)) {
                    throw new AppException(
                    "'" + s + "' está fuera del rango decimal permitido."
                    );
                }

            return valor;

               } catch (NumberFormatException e) {
                    throw new AppException(
                    "'" + s + "' no es un numero decimal valido."
                    );
                }
            }
            case FECHA: return parsearFecha(s);
            case BOOLEANO: {
                String l = s.toLowerCase(Locale.ROOT);
                if (List.of("si", "sí", "s", "true", "verdadero", "1", "tes", "y").contains(l)) return Boolean.TRUE;
                if (List.of("no", "n", "false", "0").contains(l)) return Boolean.FALSE;
                throw new AppException("'" + s + "' no es un valor Si/No valido.");
            }
            default: throw new AppException("Tipo de datos no soportado.");
        }
    }

    public static LocalDate parsearFecha(String s) {
        List<String> patrones = List.of(Config.formatoFecha(), "yyyy-MM-dd", "d/M/yyyy", "dd-MM-yyyy", "yyyy/MM/dd");
        for (String p : patrones) {
            try {
                return LocalDate.parse(s.length() > 10 ? s.substring(0, 10) : s, DateTimeFormatter.ofPattern(p));
            } catch (DateTimeParseException | IllegalArgumentException ignorado) { /* Siguiente patron */ }
        }
        throw new AppException("'" + s + "' no es una fecha valida (formato esperado: " + Config.formatoFecha() + ").");
    }

    /** Acepta "1.234,56", "1,234.56", "1234,56", "1234.56". Un unico '.' se toma como decimal. */
    static String normalizarNumero(String s) {
        String t = s.replaceAll("[\\s$€]", "");
        int coma = t.lastIndexOf(','), punto = t.lastIndexOf('.');
        if (coma >= 0 && punto >= 0) {
            t = coma > punto ? t.replace(".", "").replace(',', '.') : t.replace(",", "");
        } else if (coma >= 0) {
            t = t.replace(',', '.');
        }
        return t;
    }

    public static String mostrar(TipoDato tipo, Object v) {
        if (v == null) return "";
        switch (tipo) {
            case FECHA: return ((LocalDate) v).format(DateTimeFormatter.ofPattern(Config.formatoFecha()));
            case BOOLEANO: return ((Boolean) v) ? "Si" : "No";
            case DECIMAL: return numero((Double) v);
            default: return String.valueOf(v);
        }
    }

    public static String numero(double d) {
        DecimalFormat f = new DecimalFormat("#,##0.00", DecimalFormatSymbols.getInstance(new Locale("es", "AR")));
        return f.format(d);
    }
}
