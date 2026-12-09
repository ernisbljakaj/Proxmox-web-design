package com.proxmox.manager.dto;

public record LoginResponse(long id, String username, String role, String expiresAt) {}
