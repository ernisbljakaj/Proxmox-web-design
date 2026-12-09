package com.proxmox.manager.controller;

import com.proxmox.manager.dto.ApiResponse;
import com.proxmox.manager.model.Principal;
import com.proxmox.manager.model.User;
import com.proxmox.manager.repository.UserRepository;
import com.proxmox.manager.security.AuthorizationMiddleware;
import io.javalin.http.Context;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

public class UserController {
    private final UserRepository users;
    public UserController(UserRepository users) { this.users = users; }

    public void me(Context ctx) {
        Principal p = AuthorizationMiddleware.principal(ctx);
        ctx.json(ApiResponse.success(safe(p.user())));
    }

    public void list(Context ctx) {
        List<Map<String, Object>> out = users.findAll().stream().map(UserController::safe).toList();
        ctx.json(ApiResponse.success(out));
    }

    private static Map<String, Object> safe(User u) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("id", u.id()); m.put("username", u.username()); m.put("role", u.role());
        m.put("active", u.active()); m.put("createdAt", u.createdAt() == null ? null : u.createdAt().toString());
        return m;
    }
}
