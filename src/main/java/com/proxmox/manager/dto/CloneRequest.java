package com.proxmox.manager.dto;

public record CloneRequest(Integer newid, String name, String target, Boolean full,
                           String storage, String description, String snapname) {}
