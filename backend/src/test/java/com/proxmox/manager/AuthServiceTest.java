package com.proxmox.manager;

import com.proxmox.manager.exception.ApiException;
import com.proxmox.manager.model.ProxmoxToken;
import com.proxmox.manager.model.User;
import com.proxmox.manager.repository.TokenRepository;
import com.proxmox.manager.repository.UserRepository;
import com.proxmox.manager.security.PasswordVerifier;
import com.proxmox.manager.service.AuthService;
import com.proxmox.manager.service.SessionService;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class AuthServiceTest {
    private final UserRepository users = mock(UserRepository.class);
    private final TokenRepository tokens = mock(TokenRepository.class);
    private final PasswordVerifier verifier = mock(PasswordVerifier.class);
    private final SessionService sessions = mock(SessionService.class);
    private final AuthService auth = new AuthService(users, tokens, verifier, sessions);

    private User user(boolean active) {
        return new User(1, "testuser", "hash", "user", active, Instant.now());
    }

    @Test
    void correctPasswordCreatesSession() {
        when(users.findByUsername("testuser")).thenReturn(Optional.of(user(true)));
        when(verifier.verify("password", "hash")).thenReturn(true);
        when(tokens.findByUserId(1)).thenReturn(Optional.of(new ProxmoxToken(1, "testuser@pve", "tok", "secret")));
        when(sessions.create(1)).thenReturn(new SessionService.CreatedSession("token", Instant.now().plusSeconds(3600)));
        AuthService.LoginResult r = auth.login("testuser", "password");
        assertEquals("token", r.sessionToken());
        verify(sessions).create(1);
    }

    @Test
    void incorrectPasswordRejected() {
        when(users.findByUsername("testuser")).thenReturn(Optional.of(user(true)));
        when(verifier.verify(anyString(), anyString())).thenReturn(false);
        ApiException e = assertThrows(ApiException.class, () -> auth.login("testuser", "wrong"));
        assertEquals(401, e.status());
        verify(sessions, never()).create(anyLong());
    }

    @Test
    void inactiveUserRejected() {
        when(users.findByUsername("testuser")).thenReturn(Optional.of(user(false)));
        ApiException e = assertThrows(ApiException.class, () -> auth.login("testuser", "password"));
        assertEquals(403, e.status());
    }

    @Test
    void missingUserRejected() {
        when(users.findByUsername("ghost")).thenReturn(Optional.empty());
        ApiException e = assertThrows(ApiException.class, () -> auth.login("ghost", "password"));
        assertEquals(401, e.status());
    }

    @Test
    void missingTokenFails() {
        when(users.findByUsername("testuser")).thenReturn(Optional.of(user(true)));
        when(verifier.verify(anyString(), anyString())).thenReturn(true);
        when(tokens.findByUserId(1)).thenReturn(Optional.empty());
        ApiException e = assertThrows(ApiException.class, () -> auth.login("testuser", "password"));
        assertEquals(500, e.status());
        assertEquals("TOKEN_NOT_CONFIGURED", e.code());
    }
}
