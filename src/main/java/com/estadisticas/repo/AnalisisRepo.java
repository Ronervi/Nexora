package com.estadisticas.repo;

import java.sql.*;
import java.util.ArrayList;
import java.util.List;

public final class AnalisisRepo {
    public record Entrada(long id, long idConjunto, String nombre, String filtrosJson, String parametrosJson) {
        @Override public String toString() { return nombre; }
    }

    private AnalisisRepo() {}

    public static void guardar(
        Connection c,
        long idEmpresa,
        long idUsuario,
        long idConjunto,
        String nombre,
        String filtrosJson,
        String parametrosJson) throws SQLException {

    String sql = """
        INSERT INTO analisis_guardado(
            id_empresa,
            id_usuario,
            id_conjunto,
            nombre,
            filtros_json,
            parametros_json
        )
        SELECT d.id_empresa, u.id_usuario, d.id_conjunto, ?, ?, ?
        FROM conjunto_datos d
        INNER JOIN usuario u
            ON u.id_usuario = ?
            AND u.id_empresa = d.id_empresa
            AND u.activo = 1
        WHERE d.id_conjunto = ?
          AND d.id_empresa = ?
          AND d.archivado = 0
    """;

    try (PreparedStatement ps = c.prepareStatement(sql)) {
        ps.setString(1, nombre);
        ps.setString(2, filtrosJson);
        ps.setString(3, parametrosJson);
        ps.setLong(4, idUsuario);
        ps.setLong(5, idConjunto);
        ps.setLong(6, idEmpresa);

        int insertados = ps.executeUpdate();

        if (insertados != 1) {
            throw new SQLException(
                "No se pudo guardar el análisis: empresa, conjunto o usuario inexistente."
            );
        }
    }
}

    
public static List<Entrada> listar(Connection c, long idEmpresa, long idConjunto) throws SQLException {
    List<Entrada> r = new ArrayList<>();

    String sql = """
        SELECT a.id_analisis, a.id_conjunto, a.nombre,
               a.filtros_json, a.parametros_json
        FROM analisis_guardado a
        INNER JOIN conjunto_datos d
            ON d.id_conjunto = a.id_conjunto
           AND d.id_empresa = a.id_empresa
        WHERE a.id_empresa = ?
          AND a.id_conjunto = ?
        ORDER BY a.nombre
        """;

    try (PreparedStatement ps = c.prepareStatement(sql)) {
        ps.setLong(1, idEmpresa);
        ps.setLong(2, idConjunto);

        try (ResultSet rs = ps.executeQuery()) {
            while (rs.next()) {
                r.add(new Entrada(
                    rs.getLong(1),
                    rs.getLong(2),
                    rs.getString(3),
                    rs.getString(4),
                    rs.getString(5)
                ));
            }
        }
    }

    return r;
}


    public static void eliminar(Connection c, long idEmpresa, long id) throws SQLException {
    try (PreparedStatement ps = c.prepareStatement(
            "DELETE FROM analisis_guardado WHERE id_analisis=? AND id_empresa=?")) {

        ps.setLong(1, id);
        ps.setLong(2, idEmpresa);

        int eliminados = ps.executeUpdate();

        if (eliminados != 1) {
            throw new SQLException("Análisis inexistente.");
        }
    }
}
}
