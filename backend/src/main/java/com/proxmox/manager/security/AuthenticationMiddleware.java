package com.proxmox.manager.security;

import com.proxmox.manager.exception.AuthenticationException;
import com.proxmox.manager.model.Principal;
import com.proxmox.manager.service.AuthorizationService;
import io.javalin.http.Context;
import io.javalin.http.Handler;

/** Validates the application session on every protected HTTP request and WS upgrade. */
public class AuthenticationMiddleware implements Handler {
    public static final String COOKIE = "PM_SESSION";
    private final AuthorizationService authz;

    public AuthenticationMiddleware(AuthorizationService authz) { this.authz = authz; }

    @Override
    public void handle(Context ctx) {
        if ("POST".equalsIgnoreCase(String.valueOf(ctx.method())) && "/api/auth/login".equals(ctx.path())) return;
        String token = extractToken(ctx);
        if (token == null || token.isBlank())
            throw new AuthenticationException("UNAUTHENTICATED", "Missing session");
        Principal p = authz.authenticate(token);
        ctx.attribute("principal", p);
    }

    public static String extractToken(Context ctx) {
        String cookie = ctx.cookie(COOKIE);
        if (cookie != null && !cookie.isBlank()) return cookie;
        String auth = ctx.header("Authorization");
        if (auth != null && auth.startsWith("Bearer ")) return auth.substring(7).trim();
        return null;
    }
}
