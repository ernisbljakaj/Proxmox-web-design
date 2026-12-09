package com.proxmox.manager.controller;

import com.proxmox.manager.dto.ApiResponse;
import com.proxmox.manager.model.Principal;
import com.proxmox.manager.proxmox.ConsoleTicket;
import com.proxmox.manager.security.AuthorizationMiddleware;
import com.proxmox.manager.service.ConsoleService;
import com.proxmox.manager.util.Validation;
import io.javalin.http.Context;

import java.util.LinkedHashMap;
import java.util.Map;

public class ConsoleController {
    private final ConsoleService console;
    public ConsoleController(ConsoleService console) { this.console = console; }

    public void createTicket(Context ctx) {
        Principal p = AuthorizationMiddleware.principal(ctx);
        int vmid = Validation.vmid(ctx.pathParam("vmid"));
        ConsoleTicket t = console.open(p.creds(), vmid, ctx.queryParam("node"));
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("node", t.node()); data.put("vmid", t.vmid()); data.put("port", t.port());
        data.put("ticket", t.ticket()); data.put("password", t.password());
        data.put("wsUrl", "/api/proxmox/vms/" + t.vmid() + "/console/ws?node=" + t.node()
                + "&port=" + t.port() + "&ticket=" + java.net.URLEncoder.encode(t.ticket(), java.nio.charset.StandardCharsets.UTF_8));
        ctx.json(ApiResponse.success(data));
    }
}
