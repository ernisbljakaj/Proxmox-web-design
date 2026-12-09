package com.proxmox.manager.dto;

import java.util.LinkedHashMap;
import java.util.Map;

public record VmRequest(Integer vmid, String name, Integer memory, Integer cores, Integer sockets,
                        String ostype, String scsihw, String scsi0, String net0, String boot,
                        String ide2, String cpu, String agent, Boolean onboot,
                        String description, String tags) {

    public Map<String, Object> toForm() {
        Map<String, Object> m = new LinkedHashMap<>();
        put(m, "vmid", vmid); put(m, "name", name); put(m, "memory", memory);
        put(m, "cores", cores); put(m, "sockets", sockets); put(m, "ostype", ostype);
        put(m, "scsihw", scsihw); put(m, "scsi0", scsi0); put(m, "net0", net0);
        put(m, "boot", boot); put(m, "ide2", ide2); put(m, "cpu", cpu);
        put(m, "agent", agent); put(m, "onboot", onboot);
        put(m, "description", description); put(m, "tags", tags);
        return m;
    }

    private static void put(Map<String, Object> m, String k, Object v) {
        if (v != null) m.put(k, v);
    }
}
