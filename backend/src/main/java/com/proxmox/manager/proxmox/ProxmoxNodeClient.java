package com.proxmox.manager.proxmox;

import com.fasterxml.jackson.databind.JsonNode;
import java.util.Map;

public class ProxmoxNodeClient {
    private final ProxmoxApiClient api;
    public ProxmoxNodeClient(ProxmoxApiClient api) { this.api = api; }

    public JsonNode list(ProxmoxCredentials c) { return api.get("/nodes", Map.of(), c); }
    public JsonNode status(ProxmoxCredentials c, String node) {
        return api.get("/nodes/" + ProxmoxApiClient.enc(node) + "/status", Map.of(), c);
    }
}
