package com.proxmox.manager.proxmox;

import com.fasterxml.jackson.databind.JsonNode;
import com.proxmox.manager.dto.CloneRequest;
import com.proxmox.manager.dto.MigrateRequest;
import com.proxmox.manager.dto.ResizeRequest;

import java.util.LinkedHashMap;
import java.util.Map;

public class ProxmoxVmClient {
    private final ProxmoxApiClient api;
    public ProxmoxVmClient(ProxmoxApiClient api) { this.api = api; }

    private static String vm(String node, int vmid) {
        return "/nodes/" + ProxmoxApiClient.enc(node) + "/qemu/" + vmid;
    }

    public JsonNode clusterResources(ProxmoxCredentials c) {
        return api.get("/cluster/resources", Map.of("type", "vm"), c);
    }
    public JsonNode listQemu(ProxmoxCredentials c, String node) {
        return api.get("/nodes/" + ProxmoxApiClient.enc(node) + "/qemu", Map.of(), c);
    }
    public JsonNode config(ProxmoxCredentials c, String node, int vmid) {
        return api.get(vm(node, vmid) + "/config", Map.of(), c);
    }
    public JsonNode status(ProxmoxCredentials c, String node, int vmid) {
        return api.get(vm(node, vmid) + "/status/current", Map.of(), c);
    }
    public JsonNode lifecycle(ProxmoxCredentials c, String node, int vmid, String action) {
        return api.post(vm(node, vmid) + "/status/" + action, Map.of(), c);
    }
    public JsonNode create(ProxmoxCredentials c, String node, Map<String, Object> form) {
        return api.post("/nodes/" + ProxmoxApiClient.enc(node) + "/qemu", form, c);
    }
    public JsonNode delete(ProxmoxCredentials c, String node, int vmid) {
        return api.delete(vm(node, vmid), c);
    }
    public JsonNode clone(ProxmoxCredentials c, String node, int vmid, CloneRequest r) {
        Map<String, Object> f = new LinkedHashMap<>();
        f.put("newid", r.newid());
        if (r.name() != null) f.put("name", r.name());
        if (r.target() != null) f.put("target", r.target());
        if (r.full() != null) f.put("full", r.full());
        if (r.storage() != null) f.put("storage", r.storage());
        if (r.description() != null) f.put("description", r.description());
        if (r.snapname() != null) f.put("snapname", r.snapname());
        return api.post(vm(node, vmid) + "/clone", f, c);
    }
    public JsonNode updateConfig(ProxmoxCredentials c, String node, int vmid, Map<String, Object> form) {
        return api.put(vm(node, vmid) + "/config", form, c);
    }
    public JsonNode resize(ProxmoxCredentials c, String node, int vmid, ResizeRequest r) {
        Map<String, Object> f = new LinkedHashMap<>();
        f.put("disk", r.disk()); f.put("size", r.size());
        return api.put(vm(node, vmid) + "/resize", f, c);
    }
    public JsonNode migrate(ProxmoxCredentials c, String node, int vmid, MigrateRequest r) {
        Map<String, Object> f = new LinkedHashMap<>();
        f.put("target", r.target());
        if (r.online() != null) f.put("online", r.online());
        if (r.withLocalDisks() != null) f.put("with-local-disks", r.withLocalDisks());
        if (r.bwlimit() != null) f.put("bwlimit", r.bwlimit());
        if (r.targetstorage() != null) f.put("targetstorage", r.targetstorage());
        return api.post(vm(node, vmid) + "/migrate", f, c);
    }
}
