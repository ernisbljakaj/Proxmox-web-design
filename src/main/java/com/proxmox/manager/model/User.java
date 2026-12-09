package com.proxmox.manager.model;

import java.time.Instant;

public record User(long id, String username, String passwordHash, String role,
                   boolean active, Instant createdAt) {}
