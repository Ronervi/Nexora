package com.estadisticas.service;

import com.estadisticas.db.Db;
import com.estadisticas.model.*;
import com.estadisticas.repo.ConjuntoRepo;
import com.estadisticas.repo.RegistroRepo;
import com.estadisticas.util.AppException;
import com.estadisticas.util.Conversor;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

/** Alta, consulta, modificacion y baja de registros (RF-03). */
public final class RegistroService {
    private RegistroService() {}

    public static List<Fila> listar(long idConjunto) {
        Sesion.exigir(Permiso.CONSULTAR);
        return Db.con(c -> {
            if (ConjuntoRepo.obtener(c, Sesion.idEmpresa(), idConjunto) == null) throw new AppException("Conjunto inexistente.");
            Map<Long, Campo> campos = ConjuntoRepo.campos(c, Sesion.idEmpresa(), idConjunto, false).stream()
            .collect(Collectors.toMap(Campo::id, Function.identity()));
            return RegistroRepo.listar(c, Sesion.idEmpresa(), idConjunto, campos);
        });
    }

    /** valida y convierte textos (por id de campo) en valores tipados. Lanza AppException con mensaje claro. */
    public static Map<Campo, Object> validar(List<Campo> camposActivos, Map<Long, String> textos) {
        if (textos == null) {
           throw new AppException("Los datos del registro no pueden ser nulos.");
        }
        Map<Campo, Object> r = new LinkedHashMap<>();
        for (Campo c : camposActivos) {
            Object v;
            try {
                v = Conversor.parsear(c.tipo(), textos.get(c.id()));
            } catch (AppException e) {
                throw new AppException(c.nombre() + ": " + e.getMessage());
            } if (v == null && c.obligatorio()) throw new AppException(c.nombre() + ": es un campo obligatorio.");
            r.put(c, v);
        }
        return r;
    }

    public static long crear(long idConjunto, Map<Long, String> textos) {
        Sesion.exigir(Permiso.ESCRIBIR_REGISTROS);
        return Db.tx(c -> {
            exigirEditable(c, idConjunto);
            Map<Campo, Object> valores = validar(ConjuntoRepo.campos(c, Sesion.idEmpresa(), idConjunto, true), textos);
            long id = RegistroRepo.insertar(c, Sesion.idEmpresa(), idConjunto, Sesion.usuario().id(),valores);
            Auditor.log(c, "CREAR", "registro_datos", id, Map.of("conjunto", idConjunto));
            return id;
        });
    }

    public static void actualizar(long idConjunto, long idRegistro, Map<Long, String> textos) {
        Sesion.exigir(Permiso.ESCRIBIR_REGISTROS);
        Db.tx(c -> {
            exigirEditable(c, idConjunto);
            Map<Campo, Object> valores = validar(ConjuntoRepo.campos(c, Sesion.idEmpresa(), idConjunto, true), textos);
            RegistroRepo.reemplazarValores(c, Sesion.idEmpresa(), idConjunto, idRegistro, valores);
            Auditor.log(c, "MODIFICAR", "registro_datos", idRegistro, Map.of("conjunto", idConjunto));
            return null;
        });
    }

    public static void eliminar(long idConjunto, long idRegistro) {
        Sesion.exigir(Permiso.ESCRIBIR_REGISTROS);
        Db.tx(c -> {
            exigirEditable(c, idConjunto);
            RegistroRepo.eliminar(c, Sesion.idEmpresa(), idConjunto, idRegistro);
            Auditor.log(c, "ELIMINAR", "registro_datos", idRegistro, Map.of("conjunto", idConjunto));
            return null;
        });
    }

    static void exigirEditable(java.sql.Connection c, long idConjunto) throws java.sql.SQLException {
        Conjunto cj = ConjuntoRepo.obtener(c, Sesion.idEmpresa(), idConjunto);
        if (cj == null) throw new AppException("Conjunto inexistente.");
        if (cj.archivado()) throw new AppException("El conjunto esta archivado y no admite cambios.");
    }
}