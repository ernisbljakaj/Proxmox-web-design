package com.proxmox.manager.security;

import com.sun.jna.Library;
import com.sun.jna.Native;

public class PasswordVerifier {

    public interface CLibrary extends Library {
        CLibrary INSTANCE = Native.load("crypt", CLibrary.class);
        String crypt(String key, String setting);
    }

    public boolean verify(String raw, String hash) {
        if (raw == null || hash == null || hash.isBlank()) return false;
        try {
            String result = CLibrary.INSTANCE.crypt(raw, hash);
            return result != null && result.equals(hash);
        } catch (UnsatisfiedLinkError e) {
            System.err.println("libcrypt not available: " + e.getMessage());
            return false;
        }
    }
}