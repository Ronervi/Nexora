package com.estadisticas.repo;

import java.sql.*;
import java.util.ArrayList;
import java.util.List;

public final class AuditoriaRepo {
    public record Entrada(String fecha, String usuario, String accion, String entidad, String idEntidad, String detalle) {}

    private AuditoriaRepo() {}

    public static void registrar(
        Connection c,
        long idEmpresa,
        Long idUsuario,
        String accion,
        String entidad,
        Object idEntidad,
        String detalleJson) throws SQLException {

    String sql = """
        INSERT INTO auditoria(
            id_empresa,
            id_usuario,
            accion,
            entidad,
            id_entidad,
            detalle_json
        )
        SELECT e.id_empresa, u.id_usuario, ?, ?, ?, ?
        FROM empresa e
        LEFT JOIN usuario u
            ON u.id_usuario = ?
            AND u.id_empresa = e.id_empresa
        WHERE e.id_empresa = ?
          AND (? IS NULL OR u.id_usuario IS NOT NULL)
    """;

    try (PreparedStatement ps = c.prepareStatement(sql)) {
        ps.setString(1, accion);
        ps.setString(2, entidad);
        ps.setString(3, idEntidad == null ? null : String.valueOf(idEntidad));
        ps.setString(4, detalleJson);

        if (idUsuario == null) {
            ps.setNull(5, Types.INTEGER);
        } else {
            ps.setLong(5, idUsuario);
        }

        ps.setLong(6, idEmpresa);

        if (idUsuario == null) {
            ps.setNull(7, Types.INTEGER);
        } else {
            ps.setLong(7, idUsuario);
        }

        int insertados = ps.executeUpdate();

        if (insertados != 1) {
            throw new SQLException(
                "No se pudo registrar la auditoría: empresa o usuario inexistente."
            );
        }
    }
}

    public static List<Entrada> listar(Connection c, long idEmpresa, int limite) throws SQLException {
    if (limite < 1) {
        throw new IllegalArgumentException("El límite debe ser mayor que cero.");
    }

    List<Entrada> r = new ArrayList<>();

    String sql = """
        SELECT a.ocurrido_en,
               COALESCE(u.nombre, '(sistema)'),
               a.accion,
               a.entidad,
               a.id_entidad,
               a.detalle_json
        FROM auditoria a
        LEFT JOIN usuario u
            ON u.id_usuario = a.id_usuario
            AND u.id_empresa = a.id_empresa
        WHERE a.id_empresa = ?
        ORDER BY a.id_auditoria DESC
        LIMIT ?
        """;

    try (PreparedStatement ps = c.prepareStatement(sql)) {
        ps.setLong(1, idEmpresa);
        ps.setInt(2, limite);

        try (ResultSet rs = ps.executeQuery()) {
            while (rs.next()) {
                r.add(new Entrada(
                    rs.getString(1),
                    rs.getString(2),
                    rs.getString(3),
                    rs.getString(4),
                    rs.getString(5),
                    rs.getString(6)
                ));
            }
        }
    }
    return r;
}
}
