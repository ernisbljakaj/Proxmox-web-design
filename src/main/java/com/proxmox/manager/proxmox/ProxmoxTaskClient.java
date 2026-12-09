package com.proxmox.manager.proxmox;

import com.fasterxml.jackson.databind.JsonNode;
import java.util.Map;

public class ProxmoxTaskClient {
    private final ProxmoxApiClient api;
    public ProxmoxTaskClient(ProxmoxApiClient api) { this.api = api; }

    private static String task(String node, String upid) {
        return "/nodes/" + ProxmoxApiClient.enc(node) + "/tasks/" + ProxmoxApiClient.enc(upid);
    }
    public JsonNode status(ProxmoxCredentials c, String node, String upid) {
        return api.get(task(node, upid) + "/status", Map.of(), c);
    }
    public JsonNode log(ProxmoxCredentials c, String node, String upid, int start, int limit) {
        return api.get(task(node, upid) + "/log",
                Map.of("start", String.valueOf(start), "limit", String.valueOf(limit)), c);
    }
}
