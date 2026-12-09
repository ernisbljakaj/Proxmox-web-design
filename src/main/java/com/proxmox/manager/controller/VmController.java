package com.proxmox.manager.controller;

import com.fasterxml.jackson.databind.JsonNode;
import com.proxmox.manager.dto.*;
import com.proxmox.manager.model.Principal;
import com.proxmox.manager.security.AuthorizationMiddleware;
import com.proxmox.manager.service.VmService;
import com.proxmox.manager.util.Json;
import com.proxmox.manager.util.Validation;
import io.javalin.http.Context;

import java.util.Map;

public class VmController {
    private final VmService vms;
    public VmController(VmService vms) { this.vms = vms; }

    private static Principal p(Context ctx) { return AuthorizationMiddleware.principal(ctx); }
    private static int vmid(Context ctx) { return Validation.vmid(ctx.pathParam("vmid")); }

    public void listAll(Context ctx) { ctx.json(ApiResponse.success(vms.listAll(p(ctx).creds()))); }
    public void listByNode(Context ctx) { ctx.json(ApiResponse.success(vms.listByNode(p(ctx).creds(), ctx.pathParam("node")))); }
    public void get(Context ctx) { ctx.json(ApiResponse.success(vms.get(p(ctx).creds(), vmid(ctx)))); }
    public void status(Context ctx) { ctx.json(ApiResponse.success(vms.status(p(ctx).creds(), vmid(ctx)))); }
    public void config(Context ctx) { ctx.json(ApiResponse.success(vms.config(p(ctx).creds(), vmid(ctx)))); }

    public void start(Context ctx) { action(ctx, "start"); }
    public void shutdown(Context ctx) { action(ctx, "shutdown"); }
    public void stop(Context ctx) { action(ctx, "stop"); }
    public void reboot(Context ctx) { action(ctx, "reboot"); }
    public void reset(Context ctx) { action(ctx, "reset"); }
    public void suspend(Context ctx) { action(ctx, "suspend"); }
    public void resume(Context ctx) { action(ctx, "resume"); }

    private void action(Context ctx, String a) {
        int id = vmid(ctx);
        String upid = vms.lifecycle(p(ctx).creds(), id, a);
        ctx.status(202).json(ApiResponse.success(Map.of("vmid", id, "action", a, "upid", upid)));
    }

    public void create(Context ctx) {
        VmRequest req = Json.body(ctx, VmRequest.class);
        String upid = vms.create(p(ctx).creds(), ctx.pathParam("node"), req);
        ctx.status(201).json(ApiResponse.success(Map.of("vmid", req.vmid(), "upid", upid)));
    }

    public void delete(Context ctx) {
        int id = vmid(ctx);
        String upid = vms.delete(p(ctx).creds(), id);
        ctx.status(202).json(ApiResponse.success(Map.of("vmid", id, "upid", upid)));
    }

    public void clone(Context ctx) {
        CloneRequest req = Json.body(ctx, CloneRequest.class);
        String upid = vms.clone(p(ctx).creds(), vmid(ctx), req);
        ctx.status(202).json(ApiResponse.success(Map.of("newid", req.newid(), "upid", upid)));
    }

    @SuppressWarnings("unchecked")
    public void updateConfig(Context ctx) {
        Map<String, Object> body = Json.body(ctx, Map.class);
        JsonNode d = vms.updateConfig(p(ctx).creds(), vmid(ctx), body);
        ctx.json(ApiResponse.success(d == null || d.isNull() ? Map.of("updated", true) : d));
    }

    public void resize(Context ctx) {
        ResizeRequest req = Json.body(ctx, ResizeRequest.class);
        JsonNode d = vms.resize(p(ctx).creds(), vmid(ctx), req);
        ctx.json(ApiResponse.success(d == null || d.isNull() ? Map.of("resized", true) : d));
    }

    public void migrate(Context ctx) {
        MigrateRequest req = Json.body(ctx, MigrateRequest.class);
        String upid = vms.migrate(p(ctx).creds(), vmid(ctx), req);
        ctx.status(202).json(ApiResponse.success(Map.of("upid", upid)));
    }

    public void taskStatus(Context ctx) {
        ctx.json(ApiResponse.success(vms.taskStatus(p(ctx).creds(), ctx.pathParam("node"), ctx.pathParam("upid"))));
    }

    public void taskLog(Context ctx) {
        int start = ctx.queryParam("start") == null ? 0 : Validation.parseInt(ctx.queryParam("start"), "start");
        int limit = ctx.queryParam("limit") == null ? 50 : Validation.parseInt(ctx.queryParam("limit"), "limit");
        ctx.json(ApiResponse.success(vms.taskLog(p(ctx).creds(), ctx.pathParam("node"), ctx.pathParam("upid"), start, limit)));
    }
}
