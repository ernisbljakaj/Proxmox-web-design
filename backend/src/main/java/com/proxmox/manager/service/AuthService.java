package com.proxmox.manager.service;

import com.proxmox.manager.exception.ApiException;
import com.proxmox.manager.exception.AuthenticationException;
import com.proxmox.manager.model.User;
import com.proxmox.manager.repository.TokenRepository;
import com.proxmox.manager.repository.UserRepository;
import com.proxmox.manager.security.PasswordVerifier;

import java.time.Instant;

public class AuthService {
    private final UserRepository users;
    private final TokenRepository tokens;
    private final PasswordVerifier verifier;
    private final SessionService sessions;

    public AuthService(UserRepository users, TokenRepository tokens,
                       PasswordVerifier verifier, SessionService sessions) {
        this.users = users; this.tokens = tokens; this.verifier = verifier; this.sessions = sessions;
    }

    public record LoginResult(User user, String sessionToken, Instant expiresAt) {}

    public LoginResult login(String username, String password) {
        if (username == null || username.isBlank() || password == null || password.isEmpty())
            throw new ApiException(400, "VALIDATION_ERROR", "username and password are required");

        User user = users.findByUsername(username)
                .orElseThrow(() -> new AuthenticationException("INVALID_CREDENTIALS", "Invalid username or password"));
        if (!user.active())
            throw new ApiException(403, "ACCOUNT_DISABLED", "Account is disabled");
        if (!verifier.verify(password, user.passwordHash()))
            throw new AuthenticationException("INVALID_CREDENTIALS", "Invalid username or password");

        tokens.findByUserId(user.id())
                .orElseThrow(() -> new ApiException(500, "TOKEN_NOT_CONFIGURED", "No Proxmox API token configured for this user"));

        SessionService.CreatedSession s = sessions.create(user.id());
        return new LoginResult(user, s.token(), s.expiresAt());
    }
}
