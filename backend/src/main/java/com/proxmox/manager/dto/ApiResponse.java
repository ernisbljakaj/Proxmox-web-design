package com.proxmox.manager.dto;

import com.fasterxml.jackson.annotation.JsonInclude;

@JsonInclude(JsonInclude.Include.NON_NULL)
public record ApiResponse(boolean success, Object data, ErrorInfo error) {
    public static ApiResponse success(Object data) { return new ApiResponse(true, data, null); }
    public static ApiResponse error(String code, String message) {
        return new ApiResponse(false, null, new ErrorInfo(code, message));
    }
    public record ErrorInfo(String code, String message) {}
}
