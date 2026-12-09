package com.proxmox.manager.exception;

public class ProxmoxException extends ApiException {
    public ProxmoxException(int status, String code, String message) {
        super(status, code, message);
    }

    public static ProxmoxException fromUpstream(int upstreamStatus, String message) {
        return switch (upstreamStatus) {
            case 400 -> new ProxmoxException(422, "PROXMOX_BAD_REQUEST", message);
            case 401, 403 -> new ProxmoxException(403, "PROXMOX_PERMISSION_DENIED", message);
            case 404 -> new ProxmoxException(404, "PROXMOX_NOT_FOUND", message);
            case 409 -> new ProxmoxException(409, "PROXMOX_CONFLICT", message);
            default -> new ProxmoxException(502, "PROXMOX_API_ERROR", message);
        };
    }
}
