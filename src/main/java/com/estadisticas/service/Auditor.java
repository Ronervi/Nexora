package com.estadisticas.service;

import com.estadisticas.model.Sesion;
import com.estadisticas.model.Usuario;
import com.estadisticas.repo.AuditoriaRepo;
import com.google.gson.Gson;

import java.sql.Connection;
import java.sql.SQLException;

/** Registro de operaciones relevantes (RF-09.01). Se ejecuta dentro de la misma transsacción que la operacion. */
public final class Auditor {
    private static final Gson GSON = new Gson();
    private Auditor() {}

    public static void log(Connection c, String accion, String entidad, Object idEntidad, Object detalle) throws SQLException {
        Usuario u = Sesion.usuario();
        AuditoriaRepo.registrar(c, u.idEmpresa(), u.id(), accion, entidad, idEntidad, detalle == null ? null : GSON.toJson(detalle));
    }
}
