package com.estadisticas;

import com.estadisticas.config.Config;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;

public class ConexionDB {

    public static Connection conectar() throws SQLException {
        String url = "jdbc:sqlite:" + Config.rutaBd();
        return DriverManager.getConnection(url);
    }
}
