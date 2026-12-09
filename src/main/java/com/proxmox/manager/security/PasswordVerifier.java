package com.proxmox.manager.security;

import at.favre.lib.crypto.bcrypt.BCrypt;

import javax.crypto.SecretKeyFactory;
import javax.crypto.spec.PBEKeySpec;
import java.security.MessageDigest;
import java.util.Base64;

/** Verifies stored hashes. Supports bcrypt ($2a/$2b/$2y) and pbkdf2-sha256. No JNA/libcrypt. */
public class PasswordVerifier {

    public boolean verify(String raw, String hash) {
        if (raw == null || hash == null || hash.isBlank()) return false;
        if (hash.startsWith("$2a$") || hash.startsWith("$2b$") || hash.startsWith("$2y$")) {
            return BCrypt.verifyer().verify(raw.toCharArray(), hash.toCharArray()).verified;
        }
        if (hash.startsWith("pbkdf2-sha256$")) return verifyPbkdf2(raw, hash);
        return false;
    }

    private boolean verifyPbkdf2(String raw, String hash) {
        try {
            String[] p = hash.split("\\$");
            if (p.length != 4) return false;
            int iterations = Integer.parseInt(p[1]);
            byte[] salt = Base64.getDecoder().decode(p[2]);
            byte[] expected = Base64.getDecoder().decode(p[3]);
            PBEKeySpec spec = new PBEKeySpec(raw.toCharArray(), salt, iterations, expected.length * 8);
            byte[] actual = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).getEncoded();
            return MessageDigest.isEqual(expected, actual);
        } catch (Exception e) {
            return false;
        }
    }
}
