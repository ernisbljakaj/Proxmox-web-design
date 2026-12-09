package com.proxmox.manager.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.proxmox.manager.dto.CloneRequest;
import com.proxmox.manager.dto.MigrateRequest;
import com.proxmox.manager.dto.ResizeRequest;
import com.proxmox.manager.dto.VmRequest;
import com.proxmox.manager.exception.ApiException;
import com.proxmox.manager.proxmox.ProxmoxCredentials;
import com.proxmox.manager.proxmox.ProxmoxNodeClient;
import com.proxmox.manager.proxmox.ProxmoxTaskClient;
import com.proxmox.manager.proxmox.ProxmoxVmClient;
import com.proxmox.manager.util.Json;
import com.proxmox.manager.util.Validation;

import java.util.Map;
import java.util.Set;

public class VmService {
    private final ProxmoxVmClient vm;
    private final ProxmoxNodeClient nodes;
    private final ProxmoxTaskClient tasks;

    private static final Set<String> OSTYPES = Set.of("other","wxp","w2k","w2k3","w2k8","wvista",
            "win7","win8","win10","win11","l24","l26","solaris");
    private static final Set<String> SCSIHW = Set.of("lsi","lsi53c810","virtio-scsi-pci",
            "virtio-scsi-single","megasas","pvscsi");
    private static final Set<String> CONFIG_KEYS = Set.of("name","memory","cores","sockets","boot",
            "onboot","description","tags","agent","balloon","cpu","vga","scsihw","ostype","tablet",
            "kvm","acpi","numa","localtime","protection","machine","hotplug","cpuunits","cpulimit",
            "vcpus","shares","watchdog","smbios1","hugepages","freeze");

    public VmService(ProxmoxVmClient vm, ProxmoxNodeClient nodes, ProxmoxTaskClient tasks) {
        this.vm = vm; this.nodes = nodes; this.tasks = tasks;
    }

    /** Aggregated listing uses /cluster/resources?type=vm, which is permission-filtered by the token. */
    public JsonNode listAll(ProxmoxCredentials c) {
        ArrayNode out = Json.MAPPER.createArrayNode();
        for (JsonNode n : vm.clusterResources(c))
            if ("qemu".equals(n.path("type").asText())) out.add(n);
        return out;
    }

    public JsonNode listByNode(ProxmoxCredentials c, String node) {
        Validation.node(node);
        return vm.listQemu(c, node);
    }

    public String resolveNode(ProxmoxCredentials c, int vmid) {
        for (JsonNode n : vm.clusterResources(c))
            if (n.path("vmid").asInt() == vmid && "qemu".equals(n.path("type").asText()))
                return n.path("node").asText();
        throw new ApiException(404, "NOT_FOUND", "VM " + vmid + " not found or not accessible");
    }

    public JsonNode get(ProxmoxCredentials c, int vmid) { return vm.config(c, resolveNode(c, vmid), vmid); }
    public JsonNode status(ProxmoxCredentials c, int vmid) { return vm.status(c, resolveNode(c, vmid), vmid); }
    public JsonNode config(ProxmoxCredentials c, int vmid) { return vm.config(c, resolveNode(c, vmid), vmid); }

    public String lifecycle(ProxmoxCredentials c, int vmid, String action) {
        return vm.lifecycle(c, resolveNode(c, vmid), vmid, action).asText();
    }

    public String create(ProxmoxCredentials c, String node, VmRequest req) {
        Validation.node(node);
        validateCreate(req);
        return vm.create(c, node, req.toForm()).asText();
    }

    public String delete(ProxmoxCredentials c, int vmid) { return vm.delete(c, resolveNode(c, vmid), vmid).asText(); }

    public String clone(ProxmoxCredentials c, int vmid, CloneRequest req) {
        String node = resolveNode(c, vmid);
        Validation.vmid(req.newid());
        if (req.name() != null) Validation.name(req.name());
        if (req.target() != null) Validation.node(req.target());
        return vm.clone(c, node, vmid, req).asText();
    }

    public JsonNode updateConfig(ProxmoxCredentials c, int vmid, Map<String, Object> body) {
        String node = resolveNode(c, vmid);
        if (body == null || body.isEmpty()) throw new ApiException(400, "VALIDATION_ERROR", "config body is required");
        for (Map.Entry<String, Object> e : body.entrySet()) {
            String k = e.getKey();
            boolean allowed = CONFIG_KEYS.contains(k) || k.matches("(net|ipconfig|scsi|sata|ide|virtio|efidisk|tpmstate|rng|audio|usb|serial|parallel)\\d+");
            if (!allowed) throw new ApiException(422, "VALIDATION_ERROR", "parameter not allowed: " + k);
            Object v = e.getValue();
            if (!(v instanceof String || v instanceof Number || v instanceof Boolean))
                throw new ApiException(422, "VALIDATION_ERROR", "parameter must be scalar: " + k);
        }
        return vm.updateConfig(c, node, vmid, body);
    }

    public JsonNode resize(ProxmoxCredentials c, int vmid, ResizeRequest req) {
        String node = resolveNode(c, vmid);
        Validation.required(req.disk(), "disk");
        Validation.check(req.disk().matches("^(scsi|sata|virtio|ide|efidisk)\\d+$"), "invalid disk name");
        Validation.required(req.size(), "size");
        Validation.check(req.size().matches("^\\+\\d+[KMGT]?$"), "size must be a grow amount like +10G");
        return vm.resize(c, node, vmid, req);
    }

    public String migrate(ProxmoxCredentials c, int vmid, MigrateRequest req) {
        String node = resolveNode(c, vmid);
        Validation.node(req.target());
        return vm.migrate(c, node, vmid, req).asText();
    }

    public JsonNode taskStatus(ProxmoxCredentials c, String node, String upid) {
        Validation.node(node); Validation.upid(node, upid);
        return tasks.status(c, node, upid);
    }

    public JsonNode taskLog(ProxmoxCredentials c, String node, String upid, int start, int limit) {
        Validation.node(node); Validation.upid(node, upid);
        Validation.check(start >= 0 && limit >= 0, "start/limit must be >= 0");
        return tasks.log(c, node, upid, start, limit);
    }

    private void validateCreate(VmRequest r) {
        Validation.vmid(r.vmid());
        Validation.name(r.name());
        Validation.required(r.memory(), "memory");
        Validation.check(r.memory() >= 16 && r.memory() <= 1048576, "memory must be 16..1048576 MiB");
        Validation.required(r.cores(), "cores");
        Validation.check(r.cores() >= 1 && r.cores() <= 256, "cores must be 1..256");
        if (r.sockets() != null) Validation.check(r.sockets() >= 1 && r.sockets() <= 8, "sockets must be 1..8");
        if (r.ostype() != null) Validation.check(OSTYPES.contains(r.ostype()), "unsupported ostype");
        if (r.scsihw() != null) Validation.check(SCSIHW.contains(r.scsihw()), "unsupported scsihw");
        Validation.disk(r.scsi0());
        if (r.net0() != null) Validation.net(r.net0());
        if (r.boot() != null) Validation.check(r.boot().matches("^order=[A-Za-z0-9;.,-]+$"), "invalid boot order");
    }
}
