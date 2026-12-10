package com.estadisticas.db;

import java.sql.Connection;
import java.sql.SQLException;

@FunctionalInterface
public interface SqlFn<T> {
    T apply(Connection c) throws SQLException;
}
