package com.proxmox.manager.controller;

import com.proxmox.manager.dto.ApiResponse;
import com.proxmox.manager.model.Principal;
import com.proxmox.manager.security.AuthorizationMiddleware;
import com.proxmox.manager.service.NodeService;
import io.javalin.http.Context;

public class NodeController {
    private final NodeService nodes;
    public NodeController(NodeService nodes) { this.nodes = nodes; }

    public void list(Context ctx) {
        Principal p = AuthorizationMiddleware.principal(ctx);
        ctx.json(ApiResponse.success(nodes.list(p.creds())));
    }

    public void status(Context ctx) {
        Principal p = AuthorizationMiddleware.principal(ctx);
        ctx.json(ApiResponse.success(nodes.status(p.creds(), ctx.pathParam("node"))));
    }
}
