package com.proxmox.manager.exception;

public class AuthenticationException extends ApiException {
    public AuthenticationException(String code, String message) {
        super(401, code, message);
    }
}
