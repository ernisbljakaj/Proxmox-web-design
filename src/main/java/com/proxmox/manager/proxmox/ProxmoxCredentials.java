package com.proxmox.manager.proxmox;

/** Per-user Proxmox API credentials. toString is redacted so secrets never hit logs. */
public record ProxmoxCredentials(String proxmoxUserid, String tokenId, String tokenSecret) {
    @Override
    public String toString() {
        return "ProxmoxCredentials[" + proxmoxUserid + "!" + tokenId + "=REDACTED]";
    }
}
