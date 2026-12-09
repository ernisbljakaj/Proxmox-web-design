package com.proxmox.manager.model;

import com.proxmox.manager.proxmox.ProxmoxCredentials;

public record Principal(User user, ProxmoxCredentials creds) {}
