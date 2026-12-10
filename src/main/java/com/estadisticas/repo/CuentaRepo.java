package com.estadisticas.repo;

import com.estadisticas.model.Empresa;
import com.estadisticas.model.Rol;
import com.estadisticas.model.Usuario;
import com.estadisticas.util.Cuit;

import java.sql.*;
import java.util.ArrayList;
import java.util.List;

/** Persistencia de empresas y usuarios. */
public final class CuentaRepo {
    private CuentaRepo() {}

    public static boolean hayEmpresas(Connection c) throws SQLException {
        try (Statement s = c.createStatement(); ResultSet rs = s.executeQuery("SELECT COUNT(*) FROM empresa")) {
            return rs.next() && rs.getLong(1) > 0;
        }
    }

    
public static Empresa buscarEmpresaPorIdentificacion(
        Connection c, String identificacion) throws SQLException {

    try (PreparedStatement ps = c.prepareStatement(
            "SELECT id_empresa, nombre, identificacion, moneda, zona_horaria " +
            "FROM empresa WHERE identificacion = ? AND activa = 1")) {

        ps.setString(1, identificacion);

        try (ResultSet rs = ps.executeQuery()) {
            if (rs.next()) {
                return new Empresa(
                    rs.getLong("id_empresa"),
                    rs.getString("nombre"),
                    rs.getString("identificacion"),
                    rs.getString("moneda"),
                    rs.getString("zona_horaria")
                );
            }
            return null;
        }
    }
}

public static boolean existeIdentificacion(
        Connection c, String identificacion) throws SQLException {

    try (PreparedStatement ps = c.prepareStatement(
            "SELECT 1 FROM empresa WHERE identificacion = ? LIMIT 1")) {

        ps.setString(1, identificacion);

        try (ResultSet rs = ps.executeQuery()) {
            return rs.next();
        }
    }
}

public static boolean existeIdentificacionEnOtraEmpresa(
        Connection c, String identificacion, long idEmpresa) throws SQLException {

    try (PreparedStatement ps = c.prepareStatement(
            "SELECT 1 FROM empresa WHERE identificacion = ? AND id_empresa <> ? LIMIT 1")) {

        ps.setString(1, identificacion);
        ps.setLong(2, idEmpresa);

        try (ResultSet rs = ps.executeQuery()) {
            return rs.next();
        }
    }
}


    public static long insertarEmpresa(Connection c, String nombre, String identificacion, String moneda) throws SQLException {
        try (PreparedStatement ps = c.prepareStatement(
            "INSERT INTO empresa(nombre,identificacion,moneda) VALUES(?,?,?)", Statement.RETURN_GENERATED_KEYS)) {
                ps.setString(1, nombre);
                ps.setString(2, Cuit.normalizar(identificacion));
                ps.setString(3, moneda);
                ps.executeUpdate();
                try (ResultSet k = ps.getGeneratedKeys()) {
                    k.next(); return k.getLong(1);
                }
            }
    }

    public static Empresa obtenerEmpresa(Connection c, long id) throws SQLException {
        try (PreparedStatement ps = c.prepareStatement(
            "SELECT id_empresa,nombre,identificacion,moneda,zona_horaria FROM empresa WHERE id_empresa=?")) {
                ps.setLong(1, id);
                try (ResultSet rs = ps.executeQuery()) {
                    return rs.next() ? new Empresa(rs.getLong(1), rs.getString(2), rs.getString(3), rs.getString(4), rs.getString(5)) : null;
                }
            }
    }

    public static void actualizarEmpresa(Connection c, Empresa e) throws SQLException {
        try (PreparedStatement ps = c.prepareStatement(
            "UPDATE empresa SET nombre=?, identificacion=?, moneda=?, zona_horaria=? WHERE id_empresa=?")) {
                ps.setString(1, e.nombre());
                ps.setString(2, Cuit.normalizar(e.identificacion()));
                ps.setString(3, e.moneda());
                ps.setString(4, e.zonaHoraria());
                ps.setLong(5, e.id());
                ps.executeUpdate();
            }
    }

    public static long insertarUsuario(Connection c, long idEmpresa, String email, String nombre, String hash, Rol rol) throws SQLException {
        try (PreparedStatement ps = c.prepareStatement(
            "INSERT INTO usuario(id_empresa,email,nombre,hash_contrasena,rol) VALUES(?,?,?,?,?)", Statement.RETURN_GENERATED_KEYS)) {
                ps.setLong(1, idEmpresa);
                ps.setString(2, email);
                ps.setString(3, nombre);
                ps.setString(4, hash);
                ps.setString(5, rol.name());
                ps.executeUpdate();
                try (ResultSet k = ps.getGeneratedKeys()) {
                    k.next(); return k.getLong(1);
                }
            }
    }

    /** Usuarios con ese email junto con su hash (puede haber uno por empresa). */
    public record Credencial(Usuario usuario, String hash) {}

   

    
/** Busca las credenciales de un usuario dentro de una empresa específica. */
public static Credencial buscarPorEmail(
        Connection c, long idEmpresa, String email) throws SQLException {

    try (PreparedStatement ps = c.prepareStatement(
            "SELECT id_usuario, id_empresa, email, nombre, rol, activo, hash_contrasena " +
            "FROM usuario WHERE id_empresa = ? AND email = ?")) {

        ps.setLong(1, idEmpresa);
        ps.setString(2, email);

        try (ResultSet rs = ps.executeQuery()) {
            if (rs.next()) {
                return new Credencial(mapear(rs), rs.getString("hash_contrasena"));
            }
            return null;
        }
    }
}


    public static List<Usuario> listarUsuarios(Connection c, long idEmpresa) throws SQLException {
        List<Usuario> r = new ArrayList<>();
        try (PreparedStatement ps = c.prepareStatement(
            "SELECT id_usuario,id_empresa,email,nombre,rol,activo FROM usuario WHERE id_empresa=? ORDER BY nombre")) {
                ps.setLong(1, idEmpresa);
                try (ResultSet rs = ps.executeQuery()) {
                    while (rs.next()) r.add(mapear(rs)); 
                }
            }
            return r;
    }

    public static Usuario obtenerUsuario(
        Connection c, long idEmpresa, long idUsuario) throws SQLException {

    try (PreparedStatement ps = c.prepareStatement(
            "SELECT id_usuario,id_empresa,email,nombre,rol,activo " +
            "FROM usuario WHERE id_empresa=? AND id_usuario=?")) {

        ps.setLong(1, idEmpresa);
        ps.setLong(2, idUsuario);

        try (ResultSet rs = ps.executeQuery()) {
            return rs.next() ? mapear(rs) : null;
        }
    }
}

    public static int contarAdminsActivos(Connection c, long idEmpresa) throws SQLException {
        try (PreparedStatement ps = c.prepareStatement(
            "SELECT COUNT(*) FROM usuario WHERE id_empresa=? AND rol='ADMINISTRADOR' AND activo=1")) {
                ps.setLong(1, idEmpresa);
                try (ResultSet rs = ps.executeQuery()) {
                    rs.next(); return rs.getInt(1);
                }
            }
    }

    public static void actualizarUsuario(Connection c, long idEmpresa, long id, String nombre, Rol rol, boolean activo) throws SQLException {
        try (PreparedStatement ps = c.prepareStatement(
            "UPDATE usuario SET nombre=?, rol=?, activo=? WHERE id_usuario=? AND id_empresa=?")) {
                ps.setString(1, nombre);
                ps.setString(2, rol.name());
                ps.setInt(3, activo ? 1: 0);
                ps.setLong(4, id);
                ps.setLong(5, idEmpresa);
                ps.executeUpdate();
            }
    }

    public static void actualizarHash(Connection c, long idEmpresa, long id, String hash) throws SQLException {
        try (PreparedStatement ps = c.prepareStatement(
            "UPDATE usuario SET hash_contrasena=? WHERE id_usuario=? AND id_empresa=?")) {
                ps.setString(1, hash);
                ps.setLong(2, id);
                ps.setLong(3, idEmpresa);
                ps.executeUpdate();
            }
    }

    private static Usuario mapear(ResultSet rs) throws SQLException {
        return new Usuario(rs.getLong(1), rs.getLong(2), rs.getString(3), rs.getString(4),
    Rol.valueOf(rs.getString(5)), rs.getInt(6) == 1);
    }

    public static List<String> identificacionesDuplicadas(Connection c)
        throws SQLException {

    List<String> duplicadas = new ArrayList<>();

    try (PreparedStatement ps = c.prepareStatement(
            "SELECT identificacion "
            + "FROM empresa "
            + "WHERE identificacion IS NOT NULL "
            + "AND identificacion <> '' "
            + "GROUP BY identificacion "
            + "HAVING COUNT(*) > 1")) {

        try (ResultSet rs = ps.executeQuery()) {
            while (rs.next()) {
                duplicadas.add(rs.getString("identificacion"));
            }
        }
    }

    return duplicadas;
}
}
