
package com.estadisticas.db;

import com.estadisticas.util.AppException;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/** Acceso a SQLite: una conexion por operacion, claves foraneas activas y modo WAL. */
public final class Db {
    private static Path archivo;

    private Db() {}

    public static Path archivo() {
        return archivo;
    }

  /** Abre (o crea) la base y aplica el esquema y sus migraciones. */
    public static void iniciar(Path ruta) {
        if (ruta == null || ruta.getFileName() == null) {
            throw new AppException("La ruta de la base de datos no es válida.");
        }

        Path nuevaRuta = ruta.toAbsolutePath().normalize();

        try {
            if (nuevaRuta.getParent() != null) {
                Files.createDirectories(nuevaRuta.getParent());
                }

                try (Connection c = DriverManager.getConnection(
                    "jdbc:sqlite:" + nuevaRuta);
                     Statement s = c.createStatement()) {

                        s.execute("PRAGMA foreign_keys=ON");
                        s.execute("PRAGMA busy_timeout=5000");
                        s.execute("PRAGMA journal_mode=WAL");

                        for (String sql : cargarEsquema()) {
                            s.execute(sql);
                        }

                        aplicarMigraciones(c);
                     }

                     Path anterior = archivo;
                     archivo = nuevaRuta;

                     try {
                        verificarIntegridad();
                        verificarClavesForaneas();
                     } catch (SQLException e) {
                        archivo = anterior;
                        throw e;
                     }
            } catch (IOException | SQLException e) {
                throw new AppException(
                    "No se pudo iniciar la base de datos: " + e.getMessage(), e
                );
            }
        }

    public static Connection abrir() throws SQLException {
    Connection c = DriverManager.getConnection(
        "jdbc:sqlite:" + archivo.toAbsolutePath()
    );

    try {
        try (Statement s = c.createStatement()) {
            s.execute("PRAGMA foreign_keys=ON");
            s.execute("PRAGMA busy_timeout=5000");
        }

        return c;

    } catch (SQLException e) {
        try {
            c.close();
        } catch (SQLException ignorado) {
        }

        throw e;
    }
}

public static void verificarIntegridad() throws SQLException {
    try (Connection c = abrir();
         Statement s = c.createStatement();
         ResultSet rs = s.executeQuery("PRAGMA integrity_check")) {

        if (!rs.next()) {
            throw new SQLException(
                "No se pudo verificar la integridad de la base de datos."
            );
        }

        String resultado = rs.getString(1);

        if (!"ok".equalsIgnoreCase(resultado)) {
            throw new SQLException(
                "La base de datos presenta problemas de integridad: "
                + resultado
            );
        }
    }
}

    /** Aplica las migraciones pendientes de la base de datos. */
    private static void aplicarMigraciones(Connection c) throws SQLException {
    int version;

    try (Statement s = c.createStatement();
         ResultSet rs = s.executeQuery("PRAGMA user_version")) {
        version = rs.next() ? rs.getInt(1) : 0;
    }

    if (version > 2) {
    throw new SQLException(
        "La base de datos utiliza una versión más reciente del esquema. "
        + "Actualice la aplicación."
    );
}

    if (version < 1) {
        ejecutarMigracion(c, () -> migrarUuid(c), 1);
        version = 1;
    }

    if (version < 2) {
        ejecutarMigracion(c, () -> {
            try (Statement s = c.createStatement()) {
                s.execute(
                    "CREATE UNIQUE INDEX IF NOT EXISTS ux_empresa_identificacion "
                    + "ON empresa(identificacion) "
                    + "WHERE identificacion IS NOT NULL AND identificacion <> ''"
                );
            }
        }, 2);
    }
}

private static void ejecutarMigracion(
        Connection c, SqlMigracion migracion, int nuevaVersion
) throws SQLException {

    c.setAutoCommit(false);

    try {
        migracion.ejecutar();

        try (Statement s = c.createStatement()) {
            s.execute("PRAGMA user_version = " + nuevaVersion);
        }

        c.commit();

    } catch (SQLException | RuntimeException e) {
        try {
            c.rollback();
        } catch (SQLException errorRollback) {
            e.addSuppressed(errorRollback);
        }

        throw e;

    } finally {
        try {
            c.setAutoCommit(true);
        } catch (SQLException e) {
            try {
                c.close();
            } catch (SQLException errorCierre) {
                e.addSuppressed(errorCierre);
            }

            throw e;
        }
    }
}

@FunctionalInterface
private interface SqlMigracion {
    void ejecutar() throws SQLException;
}

    /** Agrega UUID persistentes a las entidades principales. */
    private static void migrarUuid(Connection c) throws SQLException {
        String[][] tablas = {
            {"empresa", "id_empresa"},
            {"usuario", "id_usuario"},
            {"conjunto_datos", "id_conjunto"},
            {"campo_datos", "id_campo"},
            {"registro_datos", "id_registro"},
            {"importacion", "id_importacion"},
            {"indicador", "id_indicador"},
            {"analisis_guardado", "id_analisis"},
            {"dashboard", "id_dashboard"},
            {"informe", "id_informe"},
            {"auditoria", "id_auditoria"}
        };

        for (String[] tabla : tablas) {
            agregarUuid(c, tabla[0], tabla[1]);
        }
    }

    /** Agrega la columna, completa los registros existentes y protege su unicidad. */
    private static void agregarUuid(
        Connection c, String tabla, String columnaId
) throws SQLException {

    if (!columnaExiste(c, tabla, "uuid")) {
        try (Statement s = c.createStatement()) {
            s.execute("ALTER TABLE " + tabla + " ADD COLUMN uuid TEXT");
        }
    }

    List<Long> ids = new ArrayList<>();

    try (Statement s = c.createStatement();
         ResultSet rs = s.executeQuery(
            "SELECT " + columnaId + " FROM " + tabla
          + " WHERE uuid IS NULL OR trim(uuid) = ''"
         )) {

        while (rs.next()) {
            ids.add(rs.getLong(1));
        }
    }

    try (PreparedStatement ps = c.prepareStatement(
        "UPDATE " + tabla + " SET uuid = ? WHERE " + columnaId + " = ?"
      + " AND (uuid IS NULL OR trim(uuid) = '')"
    )) {
        for (Long id : ids) {
            ps.setString(1, UUID.randomUUID().toString());
            ps.setLong(2, id);
            ps.addBatch();
        }

        ps.executeBatch();
    }

    try (Statement s = c.createStatement()) {
        s.execute(
            "CREATE UNIQUE INDEX IF NOT EXISTS ux_" + tabla + "_uuid ON "
            + tabla + "(uuid)"
        );
    }

    crearTriggerUuid(c, tabla, columnaId);
}

private static boolean columnaExiste(
        Connection c, String tabla, String columna
) throws SQLException {

    try (Statement s = c.createStatement();
         ResultSet rs = s.executeQuery("PRAGMA table_info(" + tabla + ")")) {

        while (rs.next()) {
            if (columna.equalsIgnoreCase(rs.getString("name"))) {
                return true;
            }
        }
    }

    return false;
}

    /** Genera un UUID automaticamente para las nuevas filas. */
    private static void crearTriggerUuid(
        Connection c, String tabla, String columnaId
    ) throws SQLException {

        String nombre = "trg_uuid_" + tabla + "_insert";

        String sql =
            "CREATE TRIGGER IF NOT EXISTS " + nombre
            + " AFTER INSERT ON " + tabla
            + " FOR EACH ROW"
            + " WHEN NEW.uuid IS NULL OR trim(NEW.uuid) = ''"
            + " BEGIN"
            + " UPDATE " + tabla
            + " SET uuid = lower(hex(randomblob(4))) || '-'"
            + " || lower(hex(randomblob(2))) || '-'"
            + " || lower(hex(randomblob(2))) || '-'"
            + " || lower(hex(randomblob(2))) || '-'"
            + " || lower(hex(randomblob(6)))"
            + " WHERE " + columnaId + " = NEW." + columnaId + ";"
            + " END";

        try (Statement s = c.createStatement()) {
            s.execute(sql);
        }
    }

    /** Ejecuta una operacion de lectura/escritura simple. */
    public static <T> T con(SqlFn<T> fn) {
        try (Connection c = abrir()) {
            return fn.apply(c);
        } catch (SQLException e) {
            throw traducir(e);
        }
    }

    /** Ejecuta varias operaciones en una unica transaccion (todo o nada). */
    public static <T> T tx(SqlFn<T> fn) {
        try (Connection c = abrir()) {
            c.setAutoCommit(false);

            try {
                T r = fn.apply(c);
                c.commit();
                return r;

            } catch (SQLException | RuntimeException e) {
                try {
                    c.rollback();
                } catch (SQLException errorRollback) {
                        e.addSuppressed(errorRollback);
                }

                if (e instanceof SQLException se) {
                    throw traducir(se);
                }

                throw (RuntimeException) e;
            }

        } catch (SQLException e) {
            throw traducir(e);
        }
    }

    /** Convierte errores de SQLite en mensajes comprensibles. */
    public static AppException traducir(SQLException e) {
        String m = e.getMessage() == null ? "" : e.getMessage();

        if (m.contains("El valor debe ser unico")) {
            return new AppException("El valor debe ser unico para este campo.", e);
        }

        if (m.contains("El valor no coincide")) {
            return new AppException("El valor no coincide con el tipo del campo.", e);
        }

        if (m.contains("No se puede cambiar el tipo")) {
            return new AppException("No se puede cambiar el tipo de un campo que ya tiene valores.", e);
        }

        if (m.contains("UNIQUE constraint failed")) {
            return new AppException("Ya existe un elemento con esos datos (valor duplicado).", e);
        }

        if (m.contains("FOREIGN KEY constraint failed")) {
            return new AppException("La operacion viola una relacion con otros datos.", e);
        }

        if (m.contains("SQLITE_BUSY") || m.contains("database is locked")) {
            return new AppException("La base de datos esta ocupada. Reintente en unos segundos.", e);
        }

        return new AppException("Error de almacenamiento: " + m, e);
    }

    private static List<String> cargarEsquema() throws IOException {
        try (InputStream in = Db.class.getResourceAsStream("/schema.sql")) {
            if (in == null) {
                throw new IOException("Falta schema.sql en los recursos");
            }

            String texto = new String(
                in.readAllBytes(), StandardCharsets.UTF_8
            );

            List<String> res = new ArrayList<>();

            for (String parte : texto.split("(?m)^--//\\s*$")) {
                String sql = parte.strip();

                if (!sql.isEmpty()) {
                    res.add(sql);
                }
            }

            return res;
        }
    }

    public static void verificarClavesForaneas() throws SQLException {
    try (Connection c = abrir();
         Statement s = c.createStatement();
         ResultSet rs = s.executeQuery("PRAGMA foreign_key_check")) {

        if (rs.next()) {
            throw new SQLException(
                "Se detectaron relaciones inválidas en la tabla: "
                + rs.getString("table")
            );
        }
    }
}
}
