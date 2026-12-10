package com.estadisticas.repo;

import java.sql.*;
import java.util.ArrayList;
import java.util.List;

public final class ImportacionRepo {
    public record Entrada(long id, String archivo, String formato, String estado, int leidas, int importadas,
     int rechazadas, String inicio, String detalle) {}

     private ImportacionRepo() {}

     public static void registrar(
        Connection c,
        long idEmpresa,
        long idConjunto,
        long idUsuario,
        String archivo,
        String formato,
        String estado,
        int leidas,
        int importadas,
        int rechazadas,
        String detalle) throws SQLException {

    String sql = """
        INSERT INTO importacion(
            id_conjunto,
            id_empresa,
            id_usuario,
            nombre_archivo,
            formato,
            estado,
            filas_leidas,
            filas_importadas,
            filas_rechazadas,
            detalle_errores
        )
        SELECT d.id_conjunto, d.id_empresa, u.id_usuario,
               ?, ?, ?, ?, ?, ?, ?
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
        ps.setString(1, archivo);
        ps.setString(2, formato);
        ps.setString(3, estado);
        ps.setInt(4, leidas);
        ps.setInt(5, importadas);
        ps.setInt(6, rechazadas);
        ps.setString(7, detalle);
        ps.setLong(8, idUsuario);
        ps.setLong(9, idConjunto);
        ps.setLong(10, idEmpresa);

        int insertados = ps.executeUpdate();

        if (insertados != 1) {
            throw new SQLException(
                "No se pudo registrar la importación: empresa, conjunto o usuario inexistente."
            );
        }
    }
}

        
public static List<Entrada> listar(Connection c, long idEmpresa, long idConjunto) throws SQLException {
    List<Entrada> r = new ArrayList<>();

    String sql = """
        SELECT i.id_importacion, i.nombre_archivo, i.formato, i.estado,
               i.filas_leidas, i.filas_importadas, i.filas_rechazadas,
               i.iniciada_en, i.detalle_errores
        FROM importacion i
        INNER JOIN conjunto_datos d
            ON d.id_conjunto = i.id_conjunto
           AND d.id_empresa = i.id_empresa
        WHERE i.id_empresa = ?
          AND i.id_conjunto = ?
        ORDER BY i.id_importacion DESC
        """;

    try (PreparedStatement ps = c.prepareStatement(sql)) {
        ps.setLong(1, idEmpresa);
        ps.setLong(2, idConjunto);

        try (ResultSet rs = ps.executeQuery()) {
            while (rs.next()) {
                r.add(new Entrada(
                    rs.getLong(1),
                    rs.getString(2),
                    rs.getString(3),
                    rs.getString(4),
                    rs.getInt(5),
                    rs.getInt(6),
                    rs.getInt(7),
                    rs.getString(8),
                    rs.getString(9)
                ));
            }
        }
    }

    return r;
}

}
