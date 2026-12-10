package com.estadisticas.service;

import com.estadisticas.db.Db;
import com.estadisticas.model.Permiso;
import com.estadisticas.model.Sesion;
import com.estadisticas.util.AppException;

import java.io.IOException;
import java.nio.file.*;
import java.sql.*;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.Map;

/** Copias de seguridad y restauracion verificada (RF-09). */
public final class BackupService {
    private BackupService() {}

    public static String nombreSugerido() {
        return "respaldo_" + LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyyMMdd_HHmmss")) + ".db";
    }

    private static Path validarRuta(Path archivo, String mensaje) {
    if (archivo == null || archivo.getFileName() == null) {
        throw new AppException(mensaje);
    }

    return archivo.toAbsolutePath().normalize();
}

private static boolean mismoArchivo(Path a, Path b) {
    Path rutaA = a.toAbsolutePath().normalize();
    Path rutaB = b.toAbsolutePath().normalize();

    if (rutaA.equals(rutaB)) {
        return true;
    }

    try {
        if (Files.exists(rutaA) && Files.exists(rutaB)
                && Files.isSameFile(rutaA, rutaB)) {
            return true;
        }

        Path padreA = rutaA.getParent();
        Path padreB = rutaB.getParent();

        return padreA != null
                && padreB != null
                && Files.exists(padreA)
                && Files.exists(padreB)
                && padreA.toRealPath().equals(padreB.toRealPath())
                && rutaA.getFileName().equals(rutaB.getFileName());

    } catch (IOException e) {
    throw new AppException(
            "No se pudieron verificar las rutas de los archivos.",
            e
    );
}
}

    /** Copia consistente con VACUUM INTO y reemplazo seguro del respaldo anterior. */
public static void crear(Path destino) {
    Sesion.exigir(Permiso.RESPALDO);

    Path destinoFinal = validarRuta(
        destino,
        "La ruta del respaldo no es válida."
    );
   if (mismoArchivo(
        destinoFinal,
        validarRuta(Db.archivo(), "No se pudo identificar la base activa.")
)) {
        throw new AppException(
            "No se puede guardar un respaldo sobre la base de datos activa."
        );
    }

    Path temporal = destinoFinal.resolveSibling(
        destinoFinal.getFileName() + ".temporal"
    );

    Path archivoActivo = validarRuta(
        Db.archivo(),
        "No se pudo identificar la base de datos activa."
);

if (mismoArchivo(temporal, archivoActivo)) {
    throw new AppException(
            "La ruta temporal del respaldo coincide con la base de datos activa."
    );
}

    try {
        if (destinoFinal.getParent() != null) {
            Files.createDirectories(destinoFinal.getParent());
        }

        Files.deleteIfExists(temporal);

        Db.con(c -> {
        try (PreparedStatement ps = c.prepareStatement("VACUUM INTO ?")) {
        ps.setString(1, temporal.toString());
        ps.execute();
        }

        return null;
        });

        verificar(temporal);

    Files.move(
        temporal,
        destinoFinal,
        StandardCopyOption.REPLACE_EXISTING
    );

    Db.con(c -> {
        Auditor.log(
        c,
        "RESPALDO",
        "base_datos",
        null,
        Map.of("destino", destinoFinal.toString())
    );

    return null;
    });

    } catch (IOException | RuntimeException e) {
        try {
            Files.deleteIfExists(temporal);
        } catch (IOException errorLimpieza) {
            e.addSuppressed(errorLimpieza);
        }

        throw new AppException(
            "No se pudo crear la copia de seguridad: " + e.getMessage(),
            e
        );
    }
}

    /** Comprueba que el archivo sea una base valida y coherente. Lanza AppException si no. */
    public static void verificar(Path archivo) {
    if (archivo == null || !Files.isRegularFile(archivo)) {
        throw new AppException("El archivo de respaldo no existe o la ruta no es válida.");
    }

    archivo = archivo.toAbsolutePath().normalize();
        try (Connection c = DriverManager.getConnection("jdbc:sqlite:" + archivo.toAbsolutePath());
    Statement s = c.createStatement()) {
        try (ResultSet rs = s.executeQuery("PRAGMA integrity_check")) {
            if (!rs.next() || !"ok".equalsIgnoreCase(rs.getString(1))) throw new AppException("La copia esta danada (integrity_check).");
        }
        try (ResultSet rs = s.executeQuery("PRAGMA foreign_key_check")) {
            if (rs.next()) throw new AppException("La copia tiene relaciones inconsistentes.");
        }
        for (String t : new String[]{"empresa", "usuario", "conjunto_datos", "campo_datos", "registro_datos", "valor_campo"}) {
            try (ResultSet rs = s.executeQuery("SELECT 1 FROM sqlite_master WHERE type='table' AND name='" + t + "'")) {
                if (!rs.next()) throw new AppException("El archivo no es una copia valida: falta la tabla " + t + ".");
            }
        }
    } catch (SQLException e) {
        throw new AppException("El archivo no es una base de datos valida: " + e.getMessage(), e);
    }
    }

    /** Restaura una copia valida. Antes guarda una copia de la base actual y revierte si algo falla. */
    public static void restaurar(Path origen) {
        Sesion.exigir(Permiso.RESPALDO);
        Path origenFinal = validarRuta(
        origen,
        "La ruta del archivo de respaldo no es válida."
        );

        Path archivoActivo = validarRuta(
        Db.archivo(),
        "No se pudo identificar la base de datos activa."
        );

        if (mismoArchivo(origenFinal, archivoActivo)) {
        throw new AppException(
            "No se puede restaurar la base de datos desde el mismo archivo activo."
        );
    }

verificar(origenFinal);
        Path actual = archivoActivo;
        Path previa = actual.resolveSibling(actual.getFileName() + ".antes_de_restaurar");
        if (mismoArchivo(origenFinal, previa)) {
    throw new AppException(
        "No se puede restaurar usando el archivo de respaldo preventivo."
    );
}
        try {
            Files.deleteIfExists(previa);
            Db.con(c -> {
                try (PreparedStatement ps = c.prepareStatement("VACUUM INTO ?")) {
                    ps.setString(1, previa.toAbsolutePath().toString());
                    ps.execute();
                }
                return null;
            });
            verificar(previa);
            try {
                reemplazar(origenFinal, actual);
                Db.iniciar(actual);
                verificar(actual);
                Db.con(c -> {
                    try (Statement s = c.createStatement(); ResultSet rs = s.executeQuery("SELECT COUNT(*) FROM empresa")) {
                        if (!rs.next() || rs.getLong(1) == 0) throw new SQLException("La base restaurada no tiene empresas.");
                    }
                    return null;
                });

                try {
    Files.deleteIfExists(previa);
} catch (IOException ignored) {
    // La restauración fue exitosa; se conserva la copia preventiva.
}

            } catch (IOException | RuntimeException e) {
      try {
        reemplazar(previa, actual);
        Db.iniciar(actual);
        verificar(actual);


    } catch (IOException | RuntimeException errorRecuperacion) {
        errorRecuperacion.addSuppressed(e);

        throw new AppException(
            "La restauración falló y no se pudo confirmar la recuperación "
            + "de la base original. Conservá el archivo de respaldo preventivo: "
            + previa,
            errorRecuperacion
        );
    }

    throw new AppException(
        "La restauración falló. Se recuperó la base de datos original: "
        + e.getMessage(),
        e
    );
}
        } catch (AppException e) {
    throw e;

} catch (IOException | RuntimeException e) {
    String detalle = e.getMessage() == null
            ? e.getClass().getSimpleName()
            : e.getClass().getSimpleName() + ": " + e.getMessage();

    throw new AppException(
            "No se pudo restaurar la copia. Detalle: " + detalle,
            e
    );
}
    }

    private static void reemplazar(Path origen, Path destino) throws IOException {
    Path origenFinal = origen.toAbsolutePath().normalize();
    Path destinoFinal = destino.toAbsolutePath().normalize();

    if (mismoArchivo(origenFinal, destinoFinal)) {
        throw new AppException(
                "El origen y el destino de la restauración no pueden ser iguales."
        );
    }

    Path temporal = destinoFinal.resolveSibling(
            destinoFinal.getFileName() + ".reemplazo.tmp"
    );

    if (mismoArchivo(origenFinal, temporal)) {
        throw new AppException(
                "El archivo de origen coincide con el archivo temporal."
        );
    }

    try {
        Files.copy(
                origenFinal,
                temporal,
                StandardCopyOption.REPLACE_EXISTING
        );

        verificar(temporal);

        Files.deleteIfExists(Paths.get(destinoFinal + "-wal"));
        Files.deleteIfExists(Paths.get(destinoFinal + "-shm"));

        try {
            Files.move(
                    temporal,
                    destinoFinal,
                    StandardCopyOption.REPLACE_EXISTING,
                    StandardCopyOption.ATOMIC_MOVE
            );
        } catch (AtomicMoveNotSupportedException e) {
            Files.move(
                    temporal,
                    destinoFinal,
                    StandardCopyOption.REPLACE_EXISTING
            );
        }

    } finally {
        Files.deleteIfExists(temporal);
    }
}
}
