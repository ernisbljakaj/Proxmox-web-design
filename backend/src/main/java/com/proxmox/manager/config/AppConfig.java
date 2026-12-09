package com.proxmox.manager.config;

import io.github.cdimascio.dotenv.Dotenv;
import java.time.Duration;

public record AppConfig(
        String appHost, int appPort,
        String dbHost, int dbPort, String dbName, String dbUser, String dbPassword,
        String proxmoxHost, int proxmoxPort, String proxmoxScheme,
        Duration proxmoxConnectTimeout, Duration proxmoxRequestTimeout,
        int sessionTimeoutMinutes) {

    public static AppConfig load() {
        Dotenv env = Dotenv.configure().ignoreIfMissing().load();
        return new AppConfig(
                val(env, "APP_HOST", "0.0.0.0"),
                Integer.parseInt(val(env, "APP_PORT", "8080")),
                val(env, "DB_HOST", "127.0.0.1"),
                Integer.parseInt(val(env, "DB_PORT", "3306")),
                val(env, "DB_NAME", "proxmox_manager"),
                val(env, "DB_USER", "proxmox_manager"),
                val(env, "DB_PASSWORD", ""),
                val(env, "PROXMOX_HOST", "127.0.0.1"),
                Integer.parseInt(val(env, "PROXMOX_PORT", "8006")),
                val(env, "PROXMOX_SCHEME", "https"),
                Duration.ofMillis(Long.parseLong(val(env, "PROXMOX_CONNECT_TIMEOUT", "10000"))),
                Duration.ofMillis(Long.parseLong(val(env, "PROXMOX_REQUEST_TIMEOUT", "30000"))),
                Integer.parseInt(val(env, "SESSION_TIMEOUT_MINUTES", "60")));
    }

    private static String val(Dotenv env, String key, String def) {
        String v = env.get(key);
        if (v == null || v.isBlank()) v = System.getenv(key);
        return (v == null || v.isBlank()) ? def : v;
    }
}
