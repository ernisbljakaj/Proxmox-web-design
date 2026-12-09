package com.proxmox.manager.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.proxmox.manager.exception.ApiException;
import com.proxmox.manager.proxmox.ConsoleTicket;
import com.proxmox.manager.proxmox.ProxmoxConsoleClient;
import com.proxmox.manager.proxmox.ProxmoxCredentials;
import com.proxmox.manager.util.Validation;

public class ConsoleService {
    private final VmService vms;
    private final ProxmoxConsoleClient console;

    public ConsoleService(VmService vms, ProxmoxConsoleClient console) { this.vms = vms; this.console = console; }

    public ConsoleTicket open(ProxmoxCredentials c, int vmid, String nodeOrNull) {
        String node = nodeOrNull != null ? Validation.node(nodeOrNull) : vms.resolveNode(c, vmid);
        JsonNode st = vms.status(c, vmid);
        if (!"running".equals(st.path("status").asText()))
            throw new ApiException(409, "VM_NOT_RUNNING", "VM must be running to open a console");
        return console.createVncProxy(c, node, vmid);
    }
}
