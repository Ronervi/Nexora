
package com.estadisticas.repo;

import com.estadisticas.model.Campo;
import com.estadisticas.model.Conjunto;
import com.estadisticas.model.TipoDato;

import java.sql.*;
import java.util.ArrayList;
import java.util.List;

/** Persistencia de conjuntos de datos y sus campos. */
public final class ConjuntoRepo {

    private ConjuntoRepo() {}

    public static List<Conjunto> listar(Connection c, long idEmpresa, boolean incluirArchivados) throws SQLException {
        List<Conjunto> r = new ArrayList<>();

        try (PreparedStatement ps = c.prepareStatement(
                "SELECT id_conjunto,id_empresa,nombre,descripcion,archivado " +
                "FROM conjunto_datos WHERE id_empresa=? " +
                (incluirArchivados ? "" : "AND archivado=0 ") +
                "ORDER BY nombre")) {

            ps.setLong(1, idEmpresa);

            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    r.add(new Conjunto(
                            rs.getLong(1), rs.getLong(2),
                            rs.getString(3), rs.getString(4),
                            rs.getInt(5) == 1
                    ));
                }
            }
        }

        return r;
    }

    public static Conjunto obtener(Connection c, long idEmpresa, long id) throws SQLException {
        try (PreparedStatement ps = c.prepareStatement(
                "SELECT id_conjunto,id_empresa,nombre,descripcion,archivado " +
                "FROM conjunto_datos WHERE id_empresa=? AND id_conjunto=?")) {

            ps.setLong(1, idEmpresa);
            ps.setLong(2, id);

            try (ResultSet rs = ps.executeQuery()) {
                return rs.next()
                        ? new Conjunto(rs.getLong(1), rs.getLong(2),
                                rs.getString(3), rs.getString(4),
                                rs.getInt(5) == 1)
                        : null;
            }
        }
    }

    public static long insertar(Connection c, long idEmpresa, long idUsuario,
                                String nombre, String descripcion) throws SQLException {

        try (PreparedStatement ps = c.prepareStatement(
                "INSERT INTO conjunto_datos(id_empresa,nombre,descripcion,creado_por) " +
                "VALUES(?,?,?,?)", Statement.RETURN_GENERATED_KEYS)) {

            ps.setLong(1, idEmpresa);
            ps.setString(2, nombre);
            ps.setString(3, descripcion);
            ps.setLong(4, idUsuario);
            ps.executeUpdate();

            try (ResultSet k = ps.getGeneratedKeys()) {
                if (!k.next()) throw new SQLException("No se pudo obtener el ID del conjunto.");
                return k.getLong(1);
            }
        }
    }

    public static void actualizar(Connection c, long idEmpresa, long id,
                                  String nombre, String descripcion) throws SQLException {

        try (PreparedStatement ps = c.prepareStatement(
                "UPDATE conjunto_datos SET nombre=?, descripcion=?, " +
                "actualizado_en=strftime('%Y-%m-%dT%H:%M:%fZ', 'now') " +
                "WHERE id_conjunto=? AND id_empresa=?")) {

            ps.setString(1, nombre);
            ps.setString(2, descripcion);
            ps.setLong(3, id);
            ps.setLong(4, idEmpresa);
            int filas = ps.executeUpdate();

        if (filas == 0) {
            throw new SQLException("Conjunto inexistente o no pertenece a la empresa.");
        }
        }
    }

    public static void archivar(Connection c, long idEmpresa, long id,
                                boolean archivado) throws SQLException {

        try (PreparedStatement ps = c.prepareStatement(
                "UPDATE conjunto_datos SET archivado=? " +
                "WHERE id_conjunto=? AND id_empresa=?")) {

            ps.setInt(1, archivado ? 1 : 0);
            ps.setLong(2, id);
            ps.setLong(3, idEmpresa);
            int filas = ps.executeUpdate();

        if (filas == 0) {
            throw new SQLException("Conjunto inexistente o no pertenece a la empresa.");
        }
        }
    }

    public static List<Campo> campos(Connection c, long idEmpresa,
                                     long idConjunto, boolean soloActivos) throws SQLException {

        List<Campo> r = new ArrayList<>();

        String sql =
                "SELECT c.id_campo,c.id_conjunto,c.nombre,c.clave,c.tipo_dato," +
                "c.obligatorio,c.permite_unico,c.posicion,c.activo " +
                "FROM campo_datos c " +
                "INNER JOIN conjunto_datos d ON d.id_conjunto=c.id_conjunto " +
                "WHERE d.id_empresa=? AND c.id_conjunto=? " +
                (soloActivos ? "AND c.activo=1 " : "") +
                "ORDER BY c.posicion";

        try (PreparedStatement ps = c.prepareStatement(sql)) {
            ps.setLong(1, idEmpresa);
            ps.setLong(2, idConjunto);

            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    r.add(new Campo(
                            rs.getLong(1), rs.getLong(2),
                            rs.getString(3), rs.getString(4),
                            TipoDato.valueOf(rs.getString(5)),
                            rs.getInt(6) == 1,
                            rs.getInt(7) == 1,
                            rs.getInt(8),
                            rs.getInt(9) == 1
                    ));
                }
            }
        }

        return r;
    }

    public static long insertarCampo(Connection c, long idEmpresa, long idConjunto,
                                     String nombre, String clave, TipoDato tipo,
                                     boolean obligatorio, boolean unico) throws SQLException {

        int pos;

        try (PreparedStatement ps = c.prepareStatement(
                "SELECT COALESCE(MAX(c.posicion),0)+1 " +
                "FROM campo_datos c " +
                "INNER JOIN conjunto_datos d ON d.id_conjunto=c.id_conjunto " +
                "WHERE d.id_empresa=? AND c.id_conjunto=?")) {

            ps.setLong(1, idEmpresa);
            ps.setLong(2, idConjunto);

            try (ResultSet rs = ps.executeQuery()) {
                rs.next();
                pos = rs.getInt(1);
            }
        }

        try (PreparedStatement ps = c.prepareStatement(
                "INSERT INTO campo_datos(id_conjunto,nombre,clave,tipo_dato," +
                "obligatorio,permite_unico,posicion) " +
                "SELECT d.id_conjunto,?,?,?,?,?,? " +
                "FROM conjunto_datos d WHERE d.id_empresa=? AND d.id_conjunto=?",
                Statement.RETURN_GENERATED_KEYS)) {

            ps.setString(1, nombre);
            ps.setString(2, clave);
            ps.setString(3, tipo.name());
            ps.setInt(4, obligatorio ? 1 : 0);
            ps.setInt(5, unico ? 1 : 0);
            ps.setInt(6, pos);
            ps.setLong(7, idEmpresa);
            ps.setLong(8, idConjunto);

            int insertados = ps.executeUpdate();

            if (insertados == 0) {
                throw new SQLException("El conjunto no pertenece a la empresa.");
            }

            try (ResultSet k = ps.getGeneratedKeys()) {
                if (!k.next()) throw new SQLException("No se pudo obtener el ID del campo.");
                return k.getLong(1);
            }
        }
    }

    public static void actualizarCampo(Connection c, long idEmpresa,
                                       Campo campo) throws SQLException {

        try (PreparedStatement ps = c.prepareStatement(
                "UPDATE campo_datos SET nombre=?, tipo_dato=?, obligatorio=?, " +
                "permite_unico=?, activo=? " +
                "WHERE id_campo=? AND id_conjunto=? " +
                "AND EXISTS (" +
                "SELECT 1 FROM conjunto_datos d " +
                "WHERE d.id_conjunto=campo_datos.id_conjunto AND d.id_empresa=?" +
                ")")) {

            ps.setString(1, campo.nombre());
            ps.setString(2, campo.tipo().name());
            ps.setInt(3, campo.obligatorio() ? 1 : 0);
            ps.setInt(4, campo.unico() ? 1 : 0);
            ps.setInt(5, campo.activo() ? 1 : 0);
            ps.setLong(6, campo.id());
            ps.setLong(7, campo.idConjunto());
            ps.setLong(8, idEmpresa);

            int filas = ps.executeUpdate();

        if (filas == 0) {
            throw new SQLException("Campo inexistente o no pertenece a la empresa.");
        }
        }
    }
}
