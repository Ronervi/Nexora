package com.estadisticas.model;

import com.estadisticas.util.AppException;

/** Usuario autenticado actual. Toda operacion protegida comprueba permisos aqui. */
public final class Sesion {
    private static Usuario usuario;
    private Sesion() {}

    public static void iniciar(Usuario u) {
        usuario = u;
    }
    public static void cerrar() {
        usuario = null;
    }
    public static Usuario usuario() {
        if (usuario == null) throw new AppException("No hay una sesion iniciada.");
        return usuario;
    }
    public static boolean activa() {
        return usuario != null;
    }
    public static long idEmpresa() {
        return usuario().idEmpresa();
    }
    public static boolean puede(Permiso p) {
        return usuario != null && usuario.rol().puede(p);
    }

    public static void exigir(Permiso p) {
        if (!puede(p)) throw new AppException("No tiene permisos para " + p.descripcion + ".");
    }
}
