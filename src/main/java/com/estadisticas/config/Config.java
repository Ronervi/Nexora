package com.estadisticas.config;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.Properties;

/** Configuración local de la aplicación (ruta de la BD, formato de fecha). */
public class Config {
    private static final Path DIR = Paths.get(System.getProperty("user.home"), ".estadisticas-empresariales");
    private static final Path ARCHIVO = DIR.resolve("config.properties");
    private static final Properties P = new Properties();

    static {
        try {
            if (Files.exists(ARCHIVO)) {
                try (InputStream in = Files.newInputStream(ARCHIVO)) {
                    P.load(in);
                }
            }
        } catch (IOException ignorado) { /** Se usan valores por defecto */ }
    }

    private Config() {}

    public static Path dirApp() {
        return DIR;
    }

    public static Path rutaBd() {
    return Paths.get(P.getProperty(
        "bd",
        "C:/Users/rocio/EstadisticasEmpresariales/estadisticas_empresariales.db"
    ));
}

    /** Patron de fecha (java.time) usado para mostrar e interpretar fechas. */
    public static String formatoFecha() {
        return P.getProperty("formatoFecha", "dd/MM/yyyy");
    }

    public static void set(String clave, String valor) {
        P.setProperty(clave, valor);
        try {
            Files.createDirectories(DIR);
            try (OutputStream out = Files.newOutputStream(ARCHIVO)) {
                P.store(out, "Estadisticas Empresariales");
            }
        } catch (IOException e) {
            throw new com.estadisticas.util.AppException("No se pudo guardar la configuracion: " + e.getMessage(), e);
        }
    }
}
