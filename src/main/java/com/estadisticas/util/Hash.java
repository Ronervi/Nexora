package com.estadisticas.util;

import javax.crypto.SecretKeyFactory;
import javax.crypto.spec.PBEKeySpec;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.util.Base64;

/** Hash de contrasenas con PBKDF2-HMAC-SHA256 (formato: pbkdf2$iter$sal$hash). */
public final class Hash {
    private static final int ITER = 210_000;
    private Hash() {}

    public static String hashear(char[] pass) {
        byte[] salt = new byte[16];
        new SecureRandom().nextBytes(salt);
        return "pbkdf2$" + ITER + "$" + Base64.getEncoder().encodeToString(salt) + "$"
        + Base64.getEncoder().encodeToString(derivar(pass, salt, ITER));
    }

    public static boolean verificar(char[] pass, String almacenado) {
        try {
            String[] p = almacenado.split("\\$");
            if (p.length != 4 || !p[0].equals("pbkdf2")) return false;
            byte[] esperado = Base64.getDecoder().decode(p[3]);
            byte[] real = derivar(pass, Base64.getDecoder().decode(p[2]), Integer.parseInt(p[1]));
            return MessageDigest.isEqual(esperado, real);
        } catch (RuntimeException e) {
            return false;
        }
    }

    private static byte[] derivar(char[] pass, byte[] salt, int iter) {
        try {
            PBEKeySpec spec = new PBEKeySpec(pass, salt, iter,256);
            return SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).getEncoded();
        } catch (GeneralSecurityException e) {
            throw new AppException("No se pudo calcular el hash de la contrasena.", e);
        }
    }
    
}
