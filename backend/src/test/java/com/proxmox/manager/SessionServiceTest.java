package com.proxmox.manager;

import com.proxmox.manager.config.AppConfig;
import com.proxmox.manager.model.SessionData;
import com.proxmox.manager.repository.SessionRepository;
import com.proxmox.manager.security.SessionManager;
import com.proxmox.manager.service.SessionService;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.time.Duration;
import java.time.Instant;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class SessionServiceTest {
    private final SessionRepository repo = mock(SessionRepository.class);
    private final AppConfig cfg = new AppConfig("0.0.0.0", 8080, "h", 3306, "db", "u", "p",
            "h", 8006, "https", Duration.ofSeconds(1), Duration.ofSeconds(2), 60);
    private final SessionService service = new SessionService(repo, cfg);

    @Test
    void creationStoresHashNotToken() {
        SessionService.CreatedSession s = service.create(7);
        assertNotNull(s.token());
        ArgumentCaptor<String> hash = ArgumentCaptor.forClass(String.class);
        verify(repo).insert(eq(7L), hash.capture(), any(Instant.class));
        assertEquals(64, hash.getValue().length());
        assertNotEquals(s.token(), hash.getValue());
        assertEquals(SessionManager.sha256(s.token()), hash.getValue());
    }

    @Test
    void tokensAreUnique() {
        assertNotEquals(SessionManager.newToken(), SessionManager.newToken());
    }

    @Test
    void expiredSessionNotFound() {
        when(repo.findValidByHash(anyString())).thenReturn(Optional.empty());
        assertTrue(service.findValid("whatever").isEmpty());
    }

    @Test
    void validSessionReturned() {
        when(repo.findValidByHash(anyString())).thenReturn(Optional.of(new SessionData(1, 7, Instant.now().plusSeconds(60))));
        assertTrue(service.findValid("token").isPresent());
    }

    @Test
    void invalidationDeletesByHash() {
        service.invalidate("token");
        verify(repo).deleteByHash(SessionManager.sha256("token"));
    }

    @Test
    void purgeDelegates() {
        service.purgeExpired();
        verify(repo).deleteExpired();
    }
}
