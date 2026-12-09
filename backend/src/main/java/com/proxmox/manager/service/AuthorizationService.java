package com.proxmox.manager.service;

import com.proxmox.manager.exception.ApiException;
import com.proxmox.manager.exception.AuthenticationException;
import com.proxmox.manager.model.Principal;
import com.proxmox.manager.model.ProxmoxToken;
import com.proxmox.manager.model.SessionData;
import com.proxmox.manager.model.User;
import com.proxmox.manager.proxmox.ProxmoxCredentials;
import com.proxmox.manager.repository.TokenRepository;
import com.proxmox.manager.repository.UserRepository;

public class AuthorizationService {
    private final UserRepository users;
    private final TokenRepository tokens;
    private final SessionService sessions;

    public AuthorizationService(UserRepository users, TokenRepository tokens, SessionService sessions) {
        this.users = users; this.tokens = tokens; this.sessions = sessions;
    }

    /** Resolves a raw session token to a principal, loading ONLY that user's token. */
    public Principal authenticate(String rawToken) {
        SessionData session = sessions.findValid(rawToken)
                .orElseThrow(() -> new AuthenticationException("SESSION_INVALID", "Invalid or expired session"));
        User user = users.findById(session.userId())
                .orElseThrow(() -> new AuthenticationException("UNAUTHENTICATED", "Unknown user"));
        if (!user.active()) {
            sessions.invalidate(rawToken);
            throw new ApiException(403, "ACCOUNT_DISABLED", "Account is disabled");
        }
        ProxmoxToken token = tokens.findByUserId(user.id())
                .orElseThrow(() -> new ApiException(500, "TOKEN_NOT_CONFIGURED", "No Proxmox API token configured for this user"));
        return new Principal(user, new ProxmoxCredentials(token.proxmoxUserid(), token.tokenId(), token.tokenSecret()));
    }
}
