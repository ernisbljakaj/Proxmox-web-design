package com.proxmox.manager.util;

import com.proxmox.manager.exception.ApiException;

public final class Validation {
    private Validation() {}

    public static void required(Object v, String name) {
        if (v == null || (v instanceof String s && s.isBlank()))
            throw new ApiException(400, "VALIDATION_ERROR", name + " is required");
    }

    public static void check(boolean ok, String msg) {
        if (!ok) throw new ApiException(422, "VALIDATION_ERROR", msg);
    }

    public static int parseInt(String s, String name) {
        required(s, name);
        try { return Integer.parseInt(s.trim()); }
        catch (NumberFormatException e) { throw new ApiException(400, "VALIDATION_ERROR", name + " must be an integer"); }
    }

    public static int vmid(String s) {
        int v = parseInt(s, "vmid");
        check(v >= 100 && v <= 999999999, "vmid must be between 100 and 999999999");
        return v;
    }

    public static int vmid(Integer v) {
        required(v, "vmid");
        check(v >= 100 && v <= 999999999, "vmid must be between 100 and 999999999");
        return v;
    }

    public static String node(String s) {
        required(s, "node");
        check(s.matches("[A-Za-z0-9][A-Za-z0-9._-]{0,63}"), "invalid node name");
        return s;
    }

    public static int vncPort(String s) {
        int p = parseInt(s, "port");
        check(p >= 5900 && p <= 5999, "port out of range");
        return p;
    }

    public static String ticket(String s) {
        required(s, "ticket");
        check(s.length() <= 512 && s.contains("PVEVNC:"), "invalid vncticket");
        return s;
    }

    public static void upid(String node, String upid) {
        required(upid, "upid");
        check(upid.startsWith("UPID:") && upid.length() <= 512, "invalid UPID");
        String[] parts = upid.split(":");
        check(parts.length > 1 && parts[1].equals(node), "UPID does not belong to node " + node);
    }

    public static String name(String s) {
        required(s, "name");
        check(s.matches("[A-Za-z][A-Za-z0-9-]{0,62}"), "name must be a valid DNS-like name");
        return s;
    }

    public static String disk(String s) {
        required(s, "disk");
        check(s.matches("^[A-Za-z0-9][A-Za-z0-9._-]*:\\d{1,6}(,[A-Za-z0-9._-]+=[^,\\s]+)*$"),
                "disk must be 'storage:size' with optional comma-separated options");
        return s;
    }

    public static String net(String s) {
        required(s, "net0");
        check(s.matches("^(virtio|e1000|e1000e|rtl8139|vmxnet3)(,[A-Za-z0-9._-]+=[^,\\s]+)*$")
                && s.contains("bridge="), "invalid network configuration (model + bridge required)");
        return s;
    }
}
