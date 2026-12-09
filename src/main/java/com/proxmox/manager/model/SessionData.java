package com.proxmox.manager.model;

import java.time.Instant;

public record SessionData(long id, long userId, Instant expiresAt) {}
