package com.estadisticas.repo;

import com.estadisticas.model.Campo;
import com.estadisticas.model.Fila;
import com.estadisticas.model.TipoDato;

import java.sql.*;
import java.time.LocalDate;
import java.util.*;
import java.util.stream.Collectors;

/** Persistencia de registros (modelo entidad-atributo-valor con columnas tipadas). */
public final class RegistroRepo {
    private RegistroRepo() {}

    public static List<Fila> listar(Connection c, long idEmpresa, long idConjunto, Map<Long, Campo> campos) throws SQLException {
        Map<Long, Fila> filas = new LinkedHashMap<>();
        String sql = "SELECT r.id_registro, r.creado_en, r.actualizado_en, v.id_campo, v.valor_texto, v.valor_numero, "
        + "v.valor_entero, v.valor_fecha, v.valor_booleano FROM registro_datos r "
        + "LEFT JOIN valor_campo v ON v.id_registro=r.id_registro "
        + "WHERE r.id_conjunto=? AND r.id_empresa=? AND r.archivado=0 ORDER BY r.id_registro";
        try (PreparedStatement ps = c.prepareStatement(sql)) {
            ps.setLong(1, idConjunto);
            ps.setLong(2, idEmpresa);
            ps.setFetchSize(5000);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    long id = rs.getLong(1);
                    Fila f = filas.get(id);
                    if (f == null) {
                        f = new Fila(id, new HashMap<>(), rs.getString(2), rs.getString(3));
                        filas.put(id, f);
                    }
                    long idCampo = rs.getLong(4);
                    if (rs.wasNull()) continue;
                    Campo campo = campos.get(idCampo);
                    if (campo == null) continue;
                    Object v = leer(rs, campo.tipo());
                    if (v != null) f.valores().put(idCampo, v);
                }
            }
        }
        return new ArrayList<>(filas.values());
    }

    private static Object leer(ResultSet rs, TipoDato t) throws SQLException {
        switch (t) {
            case TEXTO: return rs.getString(5);
            case DECIMAL: { double d = rs.getDouble(6); return rs.wasNull() ? null : d; }
            case ENTERO: { long l = rs.getLong(7); return rs.wasNull() ? null : l; }
            case FECHA: { String s = rs.getString(8); return s == null ? null : LocalDate.parse(s); }
            case BOOLEANO: { int b = rs.getInt(9); return rs.wasNull() ? null : b == 1; }
            default: return null;
        }
    }

    private static boolean coincideTipo(TipoDato tipo, Object valor) {
    return switch (tipo) {
        case TEXTO -> valor instanceof String;
        case DECIMAL -> valor instanceof Number n
            && Double.isFinite(n.doubleValue());
        case ENTERO -> valor instanceof Byte
                || valor instanceof Short
                || valor instanceof Integer
                || valor instanceof Long;
        case FECHA -> valor instanceof LocalDate;
        case BOOLEANO -> valor instanceof Boolean;
    };
}

    public static long insertar(Connection c, long idEmpresa, long idConjunto,
        long idUsuario, Map<Campo, Object> valores) throws SQLException {

            if (valores == null) {
    throw new SQLException("Los valores del registro no pueden ser nulos.");
}

for (Campo campo : valores.keySet()) {
    if (campo == null
            || campo.idConjunto() != idConjunto
            || !campo.activo()) {
        throw new SQLException(
            "El campo no pertenece al conjunto indicado o está inactivo."
        );
    }
}

Set<Long> camposIncluidos = valores.keySet().stream()
        .map(Campo::id)
        .collect(Collectors.toSet());

List<Campo> camposActivos = ConjuntoRepo.campos(
        c, idEmpresa, idConjunto, true
);

for (Campo campo : camposActivos) {
    if (campo.obligatorio() && !camposIncluidos.contains(campo.id())) {
        throw new SQLException(
            "Falta el campo obligatorio: " + campo.nombre()
        );
    }
}

    long id;

    String sql = """
        INSERT INTO registro_datos(id_conjunto, id_empresa, creado_por)
        SELECT d.id_conjunto, d.id_empresa, ?
        FROM conjunto_datos d
        INNER JOIN usuario u
            ON u.id_usuario = ?
            AND u.id_empresa = d.id_empresa
            AND u.activo = 1
        WHERE d.id_conjunto = ?
          AND d.id_empresa = ?
          AND d.archivado = 0
        """;

    try (PreparedStatement ps = c.prepareStatement(
            sql, Statement.RETURN_GENERATED_KEYS)) {

        ps.setLong(1, idUsuario);
        ps.setLong(2, idUsuario);
        ps.setLong(3, idConjunto);
        ps.setLong(4, idEmpresa);

        int insertados = ps.executeUpdate();

        if (insertados == 0) {
            throw new SQLException(
                "No se pudo insertar el registro: conjunto o usuario inexistente."
            );
        }

        try (ResultSet k = ps.getGeneratedKeys()) {
            if (!k.next()) {
                throw new SQLException("No se pudo obtener el ID del registro.");
            }

            id = k.getLong(1);
        }
    }

    insertarValores(c, idEmpresa, id, idConjunto, valores);

    return id;
}

        
public static void reemplazarValores(
        Connection c,
        long idEmpresa,
        long idConjunto,
        long idRegistro,
        Map<Campo, Object> valores) throws SQLException {

    if (valores == null) {
        throw new SQLException("Los valores del registro no pueden ser nulos.");
    }

    // Obtener los campos activos y actuales del conjunto.
    List<Campo> camposActivos = ConjuntoRepo.campos(
            c, idEmpresa, idConjunto, true
    );

    Map<Long, Object> valoresPorId = new HashMap<>();

    // Validar los campos recibidos y sus tipos.
    for (Map.Entry<Campo, Object> e : valores.entrySet()) {
        Campo campo = e.getKey();
        Object valor = e.getValue();

        if (campo == null
                || campo.idConjunto() != idConjunto
                || !campo.activo()) {
            throw new SQLException(
                "El campo no pertenece al conjunto indicado o está inactivo."
            );
        }

        Campo actual = camposActivos.stream()
                .filter(f -> f.id() == campo.id())
                .findFirst()
                .orElseThrow(() -> new SQLException(
                    "El campo ya no está activo o no pertenece al conjunto."
                ));

        if (valoresPorId.containsKey(actual.id())) {
            throw new SQLException("Hay campos duplicados en los valores recibidos.");
        }

        if (valor != null && !coincideTipo(actual.tipo(), valor)) {
            throw new SQLException(
                "El valor del campo '" + actual.nombre()
                + "' no coincide con el tipo de dato definido."
            );
        }

        if (valor == null && actual.obligatorio()) {
            throw new SQLException(
                "El campo '" + actual.nombre()
                + "' es obligatorio y no puede quedar vacío."
            );
        }

        valoresPorId.put(actual.id(), valor);
    }

    // Comprobar que estén incluidos todos los campos obligatorios.
    Map<Campo, Object> valoresValidados = new LinkedHashMap<>();

    for (Campo campo : camposActivos) {
        if (campo.obligatorio() && !valoresPorId.containsKey(campo.id())) {
            throw new SQLException(
                "Falta el campo obligatorio: " + campo.nombre()
            );
        }

        valoresValidados.put(campo, valoresPorId.get(campo.id()));
    }

    // Verificar que el registro pertenezca a la empresa y al conjunto.
    String validarSql = """
        SELECT 1
        FROM registro_datos
        WHERE id_registro = ?
          AND id_conjunto = ?
          AND id_empresa = ?
          AND archivado = 0
        """;

    try (PreparedStatement ps = c.prepareStatement(validarSql)) {
        ps.setLong(1, idRegistro);
        ps.setLong(2, idConjunto);
        ps.setLong(3, idEmpresa);

        try (ResultSet rs = ps.executeQuery()) {
            if (!rs.next()) {
                throw new SQLException("Registro inexistente.");
            }
        }
    }

    // Reemplazar los valores anteriores.
    String eliminarSql = """
        DELETE FROM valor_campo
        WHERE id_registro = ?
          AND id_conjunto = ?
          AND EXISTS (
              SELECT 1
              FROM registro_datos r
              WHERE r.id_registro = valor_campo.id_registro
                AND r.id_conjunto = valor_campo.id_conjunto
                AND r.id_empresa = ?
          )
        """;

    try (PreparedStatement ps = c.prepareStatement(eliminarSql)) {
        ps.setLong(1, idRegistro);
        ps.setLong(2, idConjunto);
        ps.setLong(3, idEmpresa);
        ps.executeUpdate();
    }

    insertarValores(
        c, idEmpresa, idRegistro, idConjunto, valoresValidados
    );

    String actualizarSql = """
        UPDATE registro_datos
        SET actualizado_en = strftime('%Y-%m-%dT%H:%M:%fZ', 'now')
        WHERE id_registro = ?
          AND id_conjunto = ?
          AND id_empresa = ?
        """;

    try (PreparedStatement ps = c.prepareStatement(actualizarSql)) {
        ps.setLong(1, idRegistro);
        ps.setLong(2, idConjunto);
        ps.setLong(3, idEmpresa);

        if (ps.executeUpdate() != 1) {
            throw new SQLException("No se pudo actualizar el registro.");
        }
    }
}


       public static void eliminar(Connection c, long idEmpresa, long idConjunto, long idRegistro) throws SQLException {
    try (PreparedStatement ps = c.prepareStatement("""
            DELETE FROM registro_datos
            WHERE id_registro = ?
              AND id_empresa = ?
              AND id_conjunto = ?
              AND archivado = 0
            """)) {

        ps.setLong(1, idRegistro);
        ps.setLong(2, idEmpresa);
        ps.setLong(3, idConjunto);

        int filas = ps.executeUpdate();

        if (filas == 0) {
            throw new SQLException("Registro inexistente o no pertenece al conjunto.");
        }
    }
}

      /** Valores ya existentes de un campo (para detectar duplicados). */
public static Set<Object> valoresExistentes(
        Connection c,
        long idEmpresa,
        Campo campo) throws SQLException {

            if (campo == null) {
    throw new SQLException("El campo no puede ser nulo.");
}

    Set<Object> r = new HashSet<>();

    String sql = """
        SELECT 0, 0, 0,
               v.id_campo,
               v.valor_texto,
               v.valor_numero,
               v.valor_entero,
               v.valor_fecha,
               v.valor_booleano
        FROM valor_campo v
        INNER JOIN registro_datos r
            ON r.id_registro = v.id_registro
            AND r.id_conjunto = v.id_conjunto
            AND r.id_empresa = ?
        INNER JOIN conjunto_datos d
            ON d.id_conjunto = r.id_conjunto
            AND d.id_empresa = r.id_empresa
        WHERE v.id_campo = ?
          AND d.id_conjunto = ?
          AND r.archivado = 0
        """;

    try (PreparedStatement ps = c.prepareStatement(sql)) {
        ps.setLong(1, idEmpresa);
        ps.setLong(2, campo.id());
        ps.setLong(3, campo.idConjunto());

        try (ResultSet rs = ps.executeQuery()) {
            while (rs.next()) {
                Object valor = leer(rs, campo.tipo());

                if (valor != null) {
                    r.add(valor);
                }
            }
        }
    }

    return r;
}

        private static void insertarValores(
        Connection c,
        long idEmpresa,
        long idRegistro,
        long idConjunto,
        Map<Campo, Object> valores) throws SQLException {

    String sql = """
        INSERT INTO valor_campo(
            id_registro,
            id_campo,
            id_conjunto,
            valor_texto,
            valor_numero,
            valor_entero,
            valor_fecha,
            valor_booleano
        )
        SELECT ?, ?, ?, ?, ?, ?, ?, ?
        FROM registro_datos r
        INNER JOIN campo_datos f
            ON f.id_campo = ?
            AND f.id_conjunto = r.id_conjunto
            AND f.activo = 1
        INNER JOIN conjunto_datos d
            ON d.id_conjunto = r.id_conjunto
            AND d.id_empresa = r.id_empresa
        WHERE r.id_registro = ?
          AND r.id_conjunto = ?
          AND r.id_empresa = ?
        """;

    try (PreparedStatement ps = c.prepareStatement(sql)) {

        for (Map.Entry<Campo, Object> e : valores.entrySet()) {

            Object v = e.getValue();

            Campo campo = e.getKey();

if (campo == null || campo.idConjunto() != idConjunto || !campo.activo()) {
    throw new SQLException(
        "El campo no pertenece al conjunto indicado o está inactivo."
    );
}

if (v != null && !coincideTipo(campo.tipo(), v)) {
    throw new SQLException(
        "El valor del campo '" + campo.nombre()
        + "' no coincide con el tipo de dato definido."
    );
}

           if (v == null) {
    if (e.getKey().obligatorio()) {
        throw new SQLException(
            "El campo '" + e.getKey().nombre()
            + "' es obligatorio y no puede quedar vacío."
        );
    }
    continue;
}

            ps.setLong(1, idRegistro);
            ps.setLong(2, campo.id());
            ps.setLong(3, idConjunto);

            ps.setNull(4, Types.VARCHAR);
            ps.setNull(5, Types.REAL);
            ps.setNull(6, Types.INTEGER);
            ps.setNull(7, Types.VARCHAR);
            ps.setNull(8, Types.INTEGER);

            switch (campo.tipo()) {
                case TEXTO:
                    ps.setString(4, (String) v);
                    break;
                case DECIMAL:
                    ps.setDouble(5, ((Number) v).doubleValue());
                    break;
                case ENTERO:
                    ps.setLong(6, ((Number) v).longValue());
                    break;
                case FECHA:
                    ps.setString(7, ((LocalDate) v).toString());
                    break;
                case BOOLEANO:
                    ps.setInt(8, ((Boolean) v) ? 1 : 0);
                    break;
            }

            ps.setLong(9, campo.id());
            ps.setLong(10, idRegistro);
            ps.setLong(11, idConjunto);
            ps.setLong(12, idEmpresa);

            int insertados = ps.executeUpdate();

            if (insertados != 1) {
                throw new SQLException(
                    "No se pudo insertar el valor: el campo o el registro no pertenecen a la empresa indicada."
                );
            }
        }
    }
}
}
