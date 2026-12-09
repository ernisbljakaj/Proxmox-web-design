package com.proxmox.manager.dto;

public record MigrateRequest(String target, Boolean online, Boolean withLocalDisks,
                             Integer bwlimit, String targetstorage) {}
