package com.proxmox.manager.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.proxmox.manager.proxmox.ProxmoxCredentials;
import com.proxmox.manager.proxmox.ProxmoxNodeClient;
import com.proxmox.manager.util.Validation;

public class NodeService {
    private final ProxmoxNodeClient nodes;
    public NodeService(ProxmoxNodeClient nodes) { this.nodes = nodes; }

    public JsonNode list(ProxmoxCredentials c) { return nodes.list(c); }

    public JsonNode status(ProxmoxCredentials c, String node) {
        Validation.node(node);
        return nodes.status(c, node);
    }
}
