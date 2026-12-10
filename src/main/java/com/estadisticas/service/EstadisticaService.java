package com.estadisticas.service;

import com.estadisticas.model.*;
import com.estadisticas.util.AppException;
import com.estadisticas.util.Conversor;

import java.time.LocalDate;
import java.util.*;
import java.util.stream.Collectors;

/**
 * Calculo estadistico (RF-06).
 * Politica de nulos (Rn-03): los valores vacios o no numericos se excluyen de sumas, promedios,medianas,
 * minimos y maximos; se informan como "ignorados". La cantidad cuenta registros.
 */
public final class EstadisticaService {
    private EstadisticaService() {}

    public enum Funcion { CANTIDAD, SUMA, PROMEDIO, MEDIANA, MINIMO, MAXIMO }
    public enum Periodo { NINGUNO, DIA, MES, ANIO }
    public enum Op { IGUAL, CONTIENE, ENTRE }

    public record Filtro(long idCampo, Op op, String v1, String v2) {}

    public record Parametros(long idConjunto, Long idMedida, Long idGrupo, Periodo periodo, Funcion funcion,
        List<Filtro> filtros) {}

        public record Resumen(long registros, long validos, long ignorados, double suma, Double promedio,
            Double mediana, Double minimo, Double maximo) {
                public Double valor(Funcion f) {
                    switch (f) {
                        case CANTIDAD: return (double) registros;
                        case SUMA: return validos == 0 ? null : suma;
                        case PROMEDIO: return promedio;
                        case MEDIANA: return mediana;
                        case MINIMO: return minimo;
                        default: return maximo;
                    }
                }
            }

            /** absoluta/porcentual son null cuando no se pueden calcular; aviso explica por que (RF-06.07).  */
            public record Variacion(Double absoluta, Double porcentual, String aviso) {}

            public record Grupo(String etiqueta, Resumen resumen, Double valor, List<Long> idsRegistros, Variacion variacion) {}

            public record Analisis(Resumen total, List<Grupo> grupos, int registrosFiltrados, List<String> avisos,
                List<Long> idsFiltrados) {}

                /** Los elementos mull representan valores vacios/invalidos: cuentan como registro pero no como dato. */
                public static Resumen resumir(List<Double> valores) {
                    List<Double> v = valores.stream().filter(Objects::nonNull).filter(d -> !d.isNaN() && !d.isInfinite())
                    .sorted().collect(Collectors.toList());
                    long reg = valores.size();
                    if (v.isEmpty()) return new Resumen(reg, 0, reg, 0, null, null, null, null);
                    double suma = 0;
                    for (double d : v) suma += d;
                    int n = v.size();
                    double mediana = n % 2 == 1 ? v.get(n / 2) : (v.get(n / 2 - 1) + v.get(n / 2)) / 2.0;
                    return new Resumen(reg, n, reg - n, suma, suma / n, mediana, v.get(0), v.get(n - 1));
                }

                public static Variacion variacion(double inicial, double fin) {
                    double abs = fin - inicial;
                    if (inicial == 0) return new Variacion(abs, null, "No calculable: el valor inicial es cero.");
                    return new Variacion(abs, abs * 100.0 / Math.abs(inicial), null);
                }

                public static Analisis analizar(Parametros p) {
                    Sesion.exigir(Permiso.CONSULTAR);

                    if (p == null) {
                        throw new AppException("Los parámetros del análisis son obligatorios.");
                    }

                    if (p.periodo() == null) {
                       throw new AppException("Debe seleccionar un período de agrupación.");
                    }

                    List<Campo> campos = ConjuntoService.campos(p.idConjunto(), true);
                    Map<Long, Campo> porId = campos.stream().collect(Collectors.toMap(Campo::id, c -> c));
                    Campo medida = p.idMedida() == null ? null : porId.get(p.idMedida());
                    
                    Campo grupo = p.idGrupo() == null ? null : porId.get(p.idGrupo());

                if (p.idMedida() != null && medida == null) {
                    throw new AppException("El campo de medida no existe o está inactivo.");
                }

                if (p.idGrupo() != null && grupo == null) {
                    throw new AppException("El campo de agrupación no existe o está inactivo.");
                }

                if (medida != null && !medida.tipo().esNumerico()) {
                    throw new AppException("La medida debe ser un campo numérico.");
                }

                if (medida != null && p.funcion() == null) {
                    throw new AppException("Debe seleccionar una función estadística.");
                }

                    if (medida != null && !medida.tipo().esNumerico()) throw new AppException("La medida debe ser un campo numérico.");
                    Funcion funcion = medida == null ? Funcion.CANTIDAD : p.funcion();

                    List<Fila> filas = RegistroService.listar(p.idConjunto()).stream()
                    .filter(f -> cumple(f, p.filtros(), porId)).collect(Collectors.toList());

                    Map<String, List<Fila>> grupos = new LinkedHashMap<>();
                    for (Fila f : filas) grupos.computeIfAbsent(etiqueta(f, grupo, p.periodo()), k -> new ArrayList<>()).add(f);

                    List<Grupo> lista = new ArrayList<>();
                    for (Map.Entry<String, List<Fila>> e : grupos.entrySet()) {
                        Resumen r = resumenDe(e.getValue(), medida);
                        lista.add(new Grupo(e.getKey(), r, r.valor(funcion),
                    e.getValue().stream().map(Fila::id).collect(Collectors.toList()), null));
                    }
                    boolean porFecha = grupo != null && grupo.tipo() == TipoDato.FECHA;
                    if (porFecha) lista.sort(Comparator.comparing(Grupo::etiqueta));
                    else lista.sort(Comparator.comparing((Grupo g) -> g.valor() == null ? Double.NEGATIVE_INFINITY : g.valor()).reversed());

                    if (porFecha) { //Comparacionentre periodos consecutivos (RF-06.04)
                        List<Grupo> conVar = new ArrayList<>();
                        for (int i = 0; i < lista.size(); i++) {
                            Grupo g = lista.get(i);
                            Variacion v = null;
                            if (i > 0 && g.valor() != null && lista.get(i - 1).valor() != null) v = variacion(lista.get(i - 1).valor(), g.valor());
                            conVar.add(new Grupo(g.etiqueta(), g.resumen(), g.valor(), g.idsRegistros(), v));
                        }
                        lista = conVar;    
                    }
                    Resumen total = resumenDe(filas, medida);
                    List<String> avisos = new ArrayList<>();
                    if (medida != null && total.ignorados() > 0)
                        avisos.add(total.ignorados() + " registro(s) con valor vacio en '" + medida.nombre() + "' fueron ignorados en el calculo.");
                     return new Analisis(total, lista, filas.size(), avisos, filas.stream().map(Fila::id).collect(Collectors.toList()));
                }

                private static Resumen resumenDe(List<Fila> filas, Campo medida) {
                    if (medida == null) return new Resumen(filas.size(), 0, 0, 0, null, null, null, null);
                    List<Double> v = new ArrayList<>(filas.size());
                    for (Fila f : filas) {
                        Object o = f.valor(medida.id());
                        v.add(o instanceof Number n ? n.doubleValue(): null);
                    }
                    return resumir(v);
                }

                private static String etiqueta(Fila f, Campo grupo, Periodo periodo) {
                    if (grupo == null) return "Total";
                    Object v = f.valor(grupo.id());
                    if (v == null) return "(vacio)";
                    if (v instanceof LocalDate d) {
                        switch (periodo) {
                            case DIA: return d.toString();
                            case MES: return String.format("%04d-%02d", d.getYear(), d.getMonthValue());
                            case ANIO: return String.valueOf(d.getYear());
                            default: return d.toString();
                        }
                    }
                    return Conversor.mostrar(grupo.tipo(), v);
                }

                // ---- filtros ---------------------------------------------------------------------------------------------------------

                public static boolean cumple(Fila f, List<Filtro> filtros, Map<Long, Campo> campos) {

                    if (filtros == null) return true;
                    for (Filtro fl : filtros) {

                        if (fl == null || fl.op() == null) {
                            throw new AppException("Hay un filtro incompleto o inválido.");
                        }

                        Campo c = campos.get(fl.idCampo());
                        if (c == null) throw new AppException("Un filtro usa un campo que no existe o esta inactivo.");
                        if (!cumple(fl, c, f.valor(c.id()))) return false;
                    }
                    return true;
                }

                static boolean cumple(Filtro fl, Campo c, Object v) {
                    if (v == null) return false;
                    switch (fl.op()) {
                        case IGUAL: {
                            Object x = Conversor.parsear(c.tipo(), fl.v1());
                            return x != null && comparar(v, x) == 0;
                        }
                        case CONTIENE:
                            return fl.v1() != null
                                    && Conversor.mostrar(c.tipo(), v)
                                            .toLowerCase(Locale.ROOT)
                                            .contains(fl.v1().trim().toLowerCase(Locale.ROOT));
                            default: {
                                Object a = fl.v1() == null || fl.v1().isBlank() ? null : Conversor.parsear(c.tipo(), fl.v1());
                                Object b = fl.v2() == null || fl.v2().isBlank() ? null : Conversor.parsear(c.tipo(), fl.v2());
                                if (c.tipo() == TipoDato.TEXTO || c.tipo() == TipoDato.BOOLEANO)
                                    throw new AppException("El filtro 'entre' solo aplica a campos numericos o de fecha.");
                                return (a == null || comparar(v, a) >= 0) && (b == null || comparar(v, b) <= 0);
                            }
                    }
                }

                @SuppressWarnings ({"unchecked", "rawtypes"})
                private static int comparar(Object a, Object b) {
                    if (a instanceof Number x && b instanceof Number y) return Double.compare(x.doubleValue(), y.doubleValue());
                    if (a instanceof String s && b instanceof String t) return s.compareToIgnoreCase(t);
                    return ((Comparable) a).compareTo(b);
                }
}
