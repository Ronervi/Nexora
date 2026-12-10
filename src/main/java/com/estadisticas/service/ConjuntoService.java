
package com.estadisticas.service;

import com.estadisticas.db.Db;
import com.estadisticas.model.*;
import com.estadisticas.repo.ConjuntoRepo;
import com.estadisticas.util.AppException;

import java.text.Normalizer;
import java.util.Locale;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

/** Conjuntos de datos y definicion de campos (RF-02.02 a RF-02.04, RF-03.06). */
public final class ConjuntoService {

    private ConjuntoService() {}

    public static List<Conjunto> listar(boolean incluirArchivados) {
        Sesion.exigir(Permiso.CONSULTAR);

        return Db.con(c ->
                ConjuntoRepo.listar(c, Sesion.idEmpresa(), incluirArchivados));
    }

    public static List<Campo> campos(long idConjunto, boolean soloActivos) {
        Sesion.exigir(Permiso.CONSULTAR);

        return Db.con(c -> {
            return ConjuntoRepo.campos(
                    c, Sesion.idEmpresa(), idConjunto, soloActivos);
        });
    }

    public static long crear(String nombre, String descripcion) {
        Sesion.exigir(Permiso.GESTIONAR_CONJUNTOS);
        exigirTexto(nombre, "El nombre del conjunto");

        return Db.tx(c -> {
            long id = ConjuntoRepo.insertar(
                    c, Sesion.idEmpresa(), Sesion.usuario().id(),
                    nombre.trim(), descripcion);

            Auditor.log(c, "CREAR", "conjunto_datos", id,
                    Map.of("nombre", nombre.trim()));

            return id;
        });
    }

    public static void actualizar(long id, String nombre, String descripcion) {
        Sesion.exigir(Permiso.GESTIONAR_CONJUNTOS);
        exigirTexto(nombre, "El nombre del conjunto");

        Db.tx(c -> {
            if (ConjuntoRepo.obtener(c, Sesion.idEmpresa(), id) == null) {
                throw new AppException("Conjunto inexistente.");
            }

            ConjuntoRepo.actualizar(
                    c, Sesion.idEmpresa(), id, nombre.trim(), descripcion);

            Auditor.log(c, "MODIFICAR", "conjunto_datos", id, null);
            return null;
        });
    }

    public static void archivar(long id, boolean archivado) {
        Sesion.exigir(Permiso.GESTIONAR_CONJUNTOS);

        Db.tx(c -> {
            if (ConjuntoRepo.obtener(c, Sesion.idEmpresa(), id) == null) {
                throw new AppException("Conjunto inexistente.");
            }

            ConjuntoRepo.archivar(c, Sesion.idEmpresa(), id, archivado);

            Auditor.log(c, archivado ? "ARCHIVAR" : "RESTAURAR",
                    "conjunto_datos", id, null);

            return null;
        });
    }

    public static long crearCampo(long idConjunto, String nombre,
                                  TipoDato tipo, boolean obligatorio,
                                  boolean unico) {

        Sesion.exigir(Permiso.GESTIONAR_CONJUNTOS);
        exigirTexto(nombre, "El nombre del campo");

        return Db.tx(c -> {
           Conjunto conjunto = ConjuntoRepo.obtener(c, Sesion.idEmpresa(), idConjunto);

        if (conjunto == null) {
           throw new AppException("Conjunto inexistente.");
        }

        if (conjunto.archivado()) {
           throw new AppException("No se pueden agregar campos a un conjunto archivado.");
        }

        if (tipo == null) {
           throw new AppException("Debe seleccionar un tipo de dato.");
        }

            Set<String> usadas = ConjuntoRepo.campos(
                    c, Sesion.idEmpresa(), idConjunto, false)
                    .stream()
                    .map(Campo::clave)
                    .collect(Collectors.toSet());

            String base = clave(nombre);
            String k = base;

            for (int i = 2; usadas.contains(k); i++) {
                k = base + "_" + i;
            }

            long id = ConjuntoRepo.insertarCampo(
                    c, Sesion.idEmpresa(), idConjunto,
                    nombre.trim(), k, tipo, obligatorio, unico);

            Auditor.log(c, "CREAR", "campo_datos", id,
                    Map.of("conjunto", idConjunto,
                            "nombre", nombre.trim(),
                            "tipo", tipo.name()));

            return id;
        });
    }

    public static void actualizarCampo(Campo c0, String nombre,
                                       TipoDato tipo, boolean obligatorio,
                                       boolean unico, boolean activo) {

        Sesion.exigir(Permiso.GESTIONAR_CONJUNTOS);
        exigirTexto(nombre, "El nombre del campo");

        if (c0 == null) {
            throw new AppException("Campo inexistente.");
        }

       Db.tx(c -> {
    Conjunto conjunto = ConjuntoRepo.obtener(
            c, Sesion.idEmpresa(), c0.idConjunto());

    if (conjunto == null) {
        throw new AppException("Conjunto inexistente.");
    }

    if (conjunto.archivado()) {
        throw new AppException("No se pueden modificar campos de un conjunto archivado.");
    }

    if (tipo == null) {
        throw new AppException("Debe seleccionar un tipo de dato.");
    }

    if (ConjuntoRepo.campos(
            c, Sesion.idEmpresa(), c0.idConjunto(), false)
            .stream()
            .noneMatch(campo -> campo.id() == c0.id())) {
        throw new AppException("Campo inexistente.");
    }

    ConjuntoRepo.actualizarCampo(
                    c, Sesion.idEmpresa(),
                    new Campo(
                            c0.id(),
                            c0.idConjunto(),
                            nombre.trim(),
                            c0.clave(),
                            tipo,
                            obligatorio,
                            unico,
                            c0.posicion(),
                            activo
                    ));

            Auditor.log(c, "MODIFICAR", "campo_datos", c0.id(), null);

            return null;
        });
    }

    static String clave(String nombre) {
        String s = Normalizer.normalize(
                nombre.trim(), Normalizer.Form.NFD)
                .replaceAll("\\p{M}", "")
                .toLowerCase(Locale.ROOT)
                .replaceAll("[^a-z0-9]+", "_")
                .replaceAll("^_+|_+$", "");

        return s.isEmpty() ? "campo" : s;
    }

    private static void exigirTexto(String v, String que) {
        if (v == null || v.isBlank()) {
            throw new AppException(que + " es obligatorio.");
        }
    }
}
