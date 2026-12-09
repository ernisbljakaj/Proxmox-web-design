package com.proxmox.manager.controller;

import com.proxmox.manager.config.AppConfig;
import com.proxmox.manager.dto.ApiResponse;
import com.proxmox.manager.dto.LoginRequest;
import com.proxmox.manager.dto.LoginResponse;
import com.proxmox.manager.model.Principal;
import com.proxmox.manager.security.AuthenticationMiddleware;
import com.proxmox.manager.security.AuthorizationMiddleware;
import com.proxmox.manager.service.AuthService;
import com.proxmox.manager.service.SessionService;
import com.proxmox.manager.util.Json;
import io.javalin.http.Context;

public class AuthController {
    private final AuthService auth;
    private final SessionService sessions;
    private final AppConfig cfg;

    public AuthController(AuthService auth, SessionService sessions, AppConfig cfg) {
        this.auth = auth; this.sessions = sessions; this.cfg = cfg;
    }

    public void login(Context ctx) {
        LoginRequest req = Json.body(ctx, LoginRequest.class);
        AuthService.LoginResult r = auth.login(req.username(), req.password());
        ctx.header("Set-Cookie", cookie(r.sessionToken(), cfg.sessionTimeoutMinutes() * 60));
        ctx.json(ApiResponse.success(new LoginResponse(r.user().id(), r.user().username(),
                r.user().role(), r.expiresAt().toString())));
    }

    public void logout(Context ctx) {
        sessions.invalidate(AuthenticationMiddleware.extractToken(ctx));
        ctx.header("Set-Cookie", cookie("", 0));
        ctx.json(ApiResponse.success(java.util.Map.of("loggedOut", true)));
    }

    public void me(Context ctx) {
        Principal p = AuthorizationMiddleware.principal(ctx);
        ctx.json(ApiResponse.success(new LoginResponse(p.user().id(), p.user().username(),
                p.user().role(), null)));
    }

    private static String cookie(String value, int maxAge) {
        // Plain HTTP deployment: Secure flag intentionally omitted (documented limitation).
        return AuthenticationMiddleware.COOKIE + "=" + value + "; Path=/; HttpOnly; SameSite=Lax; Max-Age=" + maxAge;
    }
}
