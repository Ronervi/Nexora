package com.estadisticas.service;

import com.estadisticas.db.Db;
import com.estadisticas.model.*;
import com.estadisticas.repo.AuditoriaRepo;
import com.estadisticas.repo.CuentaRepo;
import com.estadisticas.util.AppException;
import com.estadisticas.util.Hash;
import com.estadisticas.util.Cuit;

import java.util.List;
import java.util.Map;

/** Autenticacion, usuarios y datos de la empresa (RF-01, RF-02.01). */
public final class AuthService {
    private AuthService() {}

    public static boolean hayEmpresa() { return Db.con(CuentaRepo::hayEmpresas); }

    /** Configuración inicial: crea la empresa y su primer administrador. */
public static void crearEmpresaConAdmin(
        String empresa,
        String identificacion,
        String moneda,
        String nombreAdmin,
        String email,
        char[] pass) {

    registrarEmpresa(
        empresa,
        identificacion,
        moneda,
        nombreAdmin,
        email,
        pass
    );
}


/** Registra una empresa nueva y crea su primer administrador. */
public static void registrarEmpresa(
        String empresa,
        String cuit,
        String moneda,
        String nombreAdmin,
        String email,
        char[] pass) {

    validarUsuario(nombreAdmin, email, pass);

    if (empresa == null || empresa.isBlank()) {
        throw new AppException("El nombre de la empresa es obligatorio.");
    }

    String identificacion = Cuit.normalizar(cuit);

    if (!Cuit.esValido(identificacion)) {
        throw new AppException("El CUIT ingresado no es válido.");
    }

    if (moneda == null || !moneda.trim().matches("[A-Za-z]{3}")) {
        throw new AppException("La moneda debe tener 3 letras (ej. ARS).");
    }

    Db.tx(c -> {

        if (CuentaRepo.existeIdentificacion(c, identificacion)) {
            throw new AppException("Ya existe una empresa registrada con ese CUIT.");
        }

        long idEmpresa = CuentaRepo.insertarEmpresa(
            c,
            empresa.trim(),
            identificacion,
            moneda.trim().toUpperCase()
        );

        long idUsuario = CuentaRepo.insertarUsuario(
            c,
            idEmpresa,
            email.trim(),
            nombreAdmin.trim(),
            Hash.hashear(pass),
            Rol.ADMINISTRADOR
        );

        AuditoriaRepo.registrar(
            c,
            idEmpresa,
            idUsuario,
            "REGISTRO",
            "empresa",
            idEmpresa,
            null
        );

        return null;
    });
}


/** Inicia sesión identificando primero la empresa mediante su CUIT. */
public static Usuario login(String cuit, String email, char[] pass) {

    if (cuit == null || !Cuit.esValido(cuit)) {
        throw new AppException("El CUIT ingresado no es válido.");
    }

    if (email == null || email.isBlank() || pass == null || pass.length == 0) {
        throw new AppException("Ingrese CUIT, correo y contraseña.");
    }

    String identificacion = Cuit.normalizar(cuit);

    return Db.con(c -> {

        Empresa empresa = CuentaRepo.buscarEmpresaPorIdentificacion(
            c,
            identificacion
        );

        if (empresa == null) {
            throw new AppException("Credenciales inválidas o empresa inexistente.");
        }

        CuentaRepo.Credencial credencial = CuentaRepo.buscarPorEmail(
            c,
            empresa.id(),
            email.trim()
        );

        if (credencial == null
                || !credencial.usuario().activo()
                || !Hash.verificar(pass, credencial.hash())) {

            if (credencial != null) {
                Usuario u = credencial.usuario();

                AuditoriaRepo.registrar(
                    c,
                    u.idEmpresa(),
                    u.id(),
                    "LOGIN_FALLIDO",
                    "usuario",
                    u.id(),
                    null
                );
            }

            throw new AppException("Credenciales inválidas o usuario inactivo.");
        }

        Usuario usuario = credencial.usuario();

        Sesion.iniciar(usuario);

        Auditor.log(c, "LOGIN", "usuario", usuario.id(), null);

        return usuario;
    });
}


        public static void logout() {
            if (Sesion.activa()) {
                Db.con(c -> { Auditor.log(c, "LOGOUT", "usuario", Sesion.usuario().id(), null); return null; });
            }
            Sesion.cerrar();
        }

        public static List<Usuario> listarUsuarios() {
            Sesion.exigir(Permiso.GESTIONAR_USUARIOS);
           return Db.con(c -> CuentaRepo.listarUsuarios(c, Sesion.idEmpresa()));
        }

        public static void crearUsuario(String nombre, String email, char[] pass, Rol rol) {
    Sesion.exigir(Permiso.GESTIONAR_USUARIOS);

    validarUsuario(nombre, email, pass);

    if (rol == null) {
        throw new AppException("Debe seleccionar un rol para el usuario.");
    }

    Db.tx(c -> {
        long id = CuentaRepo.insertarUsuario(
                c, Sesion.idEmpresa(), email.trim(), nombre.trim(),
                Hash.hashear(pass), rol);

        Auditor.log(c, "CREAR", "usuario", id,
                Map.of("email", email.trim(), "rol", rol.name()));

        return null;
    });
}

        public static void modificarUsuario(Usuario u, String nombre, Rol rol, boolean activo) {
    Sesion.exigir(Permiso.GESTIONAR_USUARIOS);

    if (u == null) throw new AppException("El usuario es obligatorio.");
    if (nombre == null || nombre.isBlank()) throw new AppException("El nombre es obligatorio.");
    if (rol == null) throw new AppException("El rol es obligatorio.");

    Db.tx(c -> {
        long idEmpresa = Sesion.idEmpresa();

        Usuario actual = CuentaRepo.obtenerUsuario(c, idEmpresa, u.id());

        if (actual == null) {
            throw new AppException("El usuario no existe en esta empresa.");
        }

        boolean pierdeAdmin = actual.rol() == Rol.ADMINISTRADOR
                && actual.activo()
                && (rol != Rol.ADMINISTRADOR || !activo);

        if (pierdeAdmin && CuentaRepo.contarAdminsActivos(c, idEmpresa) <= 1) {
            throw new AppException(
                    "Debe quedar al menos un administrador activo.");
        }

        if (actual.id() == Sesion.usuario().id()
                && (rol != actual.rol() || !activo)) {
            throw new AppException(
                    "No puede cambiar su propio rol ni desactivar su usuario.");
        }

        CuentaRepo.actualizarUsuario(
                c, idEmpresa, actual.id(), nombre.trim(), rol, activo);

        Auditor.log(c, activo ? "MODIFICAR" : "DESACTIVAR",
                "usuario", actual.id(),
                Map.of("rol", rol.name(), "activo", activo));

        return null;
    });
}

        
        public static void cambiarContrasena(Usuario u, char[] nueva) {

    if (!Sesion.activa()) {
       throw new AppException("Debe iniciar sesión para cambiar una contraseña.");
    }

    if (u == null) {
        throw new AppException("El usuario es obligatorio.");
    }

    Usuario sesion = Sesion.usuario();
    boolean propia = u.id() == sesion.id();

    if (!propia) {
        Sesion.exigir(Permiso.GESTIONAR_USUARIOS);
    }

    validarPass(nueva);

    Db.tx(c -> {
        long idEmpresa = Sesion.idEmpresa();

        Usuario actual = CuentaRepo.obtenerUsuario(c, idEmpresa, u.id());

        if (actual == null) {
            throw new AppException("El usuario no existe en esta empresa.");
        }

        CuentaRepo.actualizarHash(
            c, idEmpresa, actual.id(), Hash.hashear(nueva)
        );

        Auditor.log(c, "CAMBIAR_CONTRASENA", "usuario", actual.id(), null);

        return null;
    });
}        

       
        public static Empresa empresa() { return Db.con(c -> CuentaRepo.obtenerEmpresa(c, Sesion.idEmpresa())); }

        public static void actualizarEmpresa(String nombre, String identificacion, String moneda, String zona) {
    Sesion.exigir(Permiso.CONFIGURAR_EMPRESA);

    if (nombre == null || nombre.isBlank()) {
        throw new AppException("El nombre de la empresa es obligatorio.");
    }

    String cuit = Cuit.normalizar(identificacion);

    if (!Cuit.esValido(cuit)) {
        throw new AppException("El CUIT ingresado no es válido.");
    }

    if (moneda == null || !moneda.trim().matches("[A-Za-z]{3}")) {
        throw new AppException("La moneda debe contener exactamente 3 letras.");
    }

    if (zona == null || zona.isBlank()) {
        throw new AppException("La zona horaria es obligatoria.");
    }

    Db.tx(c -> {
        long idEmpresa = Sesion.idEmpresa();

        if (CuentaRepo.existeIdentificacionEnOtraEmpresa(c, cuit, idEmpresa)) {
            throw new AppException("Ya existe otra empresa registrada con ese CUIT.");
        }

        CuentaRepo.actualizarEmpresa(c, new Empresa(
            idEmpresa,
            nombre.trim(),
            cuit,
            moneda.trim().toUpperCase(),
            zona.trim()
        ));

        Auditor.log(c, "MODIFICAR", "empresa", idEmpresa, null);
        return null;
    });
}

        private static void validarUsuario(String nombre, String email, char[] pass) {
            if (nombre == null || nombre.isBlank()) throw new AppException("El nombre es obligatorio.");
            if (email == null || !email.matches("^[^@\\s]+@[^@\\s]+\\.[^@\\s]+$")) throw new AppException("Correo electrónico inválido.");
            validarPass(pass);
        }

        private static void validarPass(char[] pass) {
            if (pass == null || pass.length < 8) throw new AppException("La contrasena debe tener al menos 8 caracteres.");
        }
}
