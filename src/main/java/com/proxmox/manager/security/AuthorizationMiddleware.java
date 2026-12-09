package com.proxmox.manager.security;

import com.proxmox.manager.exception.ApiException;
import com.proxmox.manager.exception.AuthenticationException;
import com.proxmox.manager.model.Principal;
import io.javalin.http.Context;
import io.javalin.http.Handler;

/** Role gate + helper to read the authenticated principal. */
public class AuthorizationMiddleware implements Handler {
    private final String role;
    public AuthorizationMiddleware(String role) { this.role = role; }

    @Override
    public void handle(Context ctx) { requireRole(ctx, role); }

    public static Principal principal(Context ctx) {
        Principal p = ctx.attribute("principal");
        if (p == null) throw new AuthenticationException("UNAUTHENTICATED", "Not authenticated");
        return p;
    }

    public static void requireRole(Context ctx, String role) {
        Principal p = principal(ctx);
        if (!p.user().role().equalsIgnoreCase(role))
            throw new ApiException(403, "FORBIDDEN", "Insufficient permissions");
    }
}
