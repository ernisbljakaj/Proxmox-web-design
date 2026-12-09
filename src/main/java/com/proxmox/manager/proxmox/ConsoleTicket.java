package com.proxmox.manager.proxmox;

public record ConsoleTicket(String node, int vmid, int port, String ticket, String password, String wsUrl) {}
