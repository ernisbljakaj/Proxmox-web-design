package com.proxmox.manager.model;

public record ProxmoxToken(long userId, String proxmoxUserid, String tokenId, String tokenSecret) {}
