package com.proxmox.manager.service;

import com.proxmox.manager.config.AppConfig;
import com.proxmox.manager.model.SessionData;
import com.proxmox.manager.repository.SessionRepository;
import com.proxmox.manager.security.SessionManager;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Optional;

public class SessionService {
    private final SessionRepository repo;
    private final AppConfig cfg;

    public SessionService(SessionRepository repo, AppConfig cfg) { this.repo = repo; this.cfg = cfg; }

    public record CreatedSession(String token, Instant expiresAt) {}

    public CreatedSession create(long userId) {
        String token = SessionManager.newToken();
        Instant expires = Instant.now().plus(cfg.sessionTimeoutMinutes(), ChronoUnit.MINUTES);
        repo.insert(userId, SessionManager.sha256(token), expires);
        return new CreatedSession(token, expires);
    }

    public Optional<SessionData> findValid(String token) {
        if (token == null || token.isBlank()) return Optional.empty();
        return repo.findValidByHash(SessionManager.sha256(token));
    }

    public void invalidate(String token) {
        if (token != null && !token.isBlank()) repo.deleteByHash(SessionManager.sha256(token));
    }

    public void purgeExpired() { repo.deleteExpired(); }
}
