package com.proxmox.manager.proxmox;

public final class ProxmoxAuthProvider {
    private ProxmoxAuthProvider() {}

    public static String header(ProxmoxCredentials c) {
        String full = c.tokenId().contains("!") ? c.tokenId() : c.proxmoxUserid() + "!" + c.tokenId();
        return "PVEAPIToken=" + full + "=" + c.tokenSecret();
    }
}
