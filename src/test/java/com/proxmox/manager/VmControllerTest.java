package com.proxmox.manager;

import com.proxmox.manager.config.AppConfig;
import com.proxmox.manager.model.Principal;
import com.proxmox.manager.model.User;
import com.proxmox.manager.proxmox.ProxmoxCredentials;
import com.proxmox.manager.repository.UserRepository;
import com.proxmox.manager.security.AuthenticationMiddleware;
import com.proxmox.manager.service.*;
import com.proxmox.manager.util.Json;
import io.javalin.Javalin;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.time.Instant;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class VmControllerTest {
    private Javalin app;
    private int port;
    private final HttpClient client = HttpClient.newHttpClient();
    private final VmService vms = mock(VmService.class);
    private final AuthorizationService authz = mock(AuthorizationService.class);

    @BeforeEach
    void setup() {
        AppConfig cfg = new AppConfig("127.0.0.1", 0, "h", 3306, "db", "u", "p",
                "h", 8006, "http", Duration.ofSeconds(1), Duration.ofSeconds(2), 60);
        Principal principal = new Principal(new User(1, "testuser", "hash", "user", true, Instant.now()),
                new ProxmoxCredentials("testuser@pve", "tok", "secret"));
        when(authz.authenticate(anyString())).thenReturn(principal);
        app = Main.createApp(cfg, mock(AuthService.class), mock(SessionService.class), authz,
                mock(NodeService.class), vms, mock(ConsoleService.class), mock(UserRepository.class),
                new AuthenticationMiddleware(authz), null);
        app.start("127.0.0.1", 0);
        port = app.port();
    }

    @AfterEach
    void teardown() { app.stop(); }

    private HttpResponse<String> get(String path, boolean auth) throws Exception {
        HttpRequest.Builder b = HttpRequest.newBuilder(URI.create("http://127.0.0.1:" + port + path)).GET();
        if (auth) b.header("Cookie", "PM_SESSION=abc");
        return client.send(b.build(), HttpResponse.BodyHandlers.ofString());
    }

    @Test
    void listReturnsSuccessJson() throws Exception {
        when(vms.listAll(any())).thenReturn(Json.MAPPER.createArrayNode());
        HttpResponse<String> r = get("/api/proxmox/vms", true);
        assertEquals(200, r.statusCode());
        assertTrue(r.body().contains("\"success\":true"));
    }

    @Test
    void unauthenticatedIs401() throws Exception {
        HttpResponse<String> r = get("/api/proxmox/vms", false);
        assertEquals(401, r.statusCode());
        assertTrue(r.body().contains("\"success\":false"));
    }

    @Test
    void unknownRouteIs404Json() throws Exception {
        HttpResponse<String> r = get("/api/does-not-exist", true);
        assertEquals(404, r.statusCode());
        assertTrue(r.body().contains("NOT_FOUND"));
    }

    @Test
    void malformedBodyIs400() throws Exception {
        HttpRequest req = HttpRequest.newBuilder(URI.create("http://127.0.0.1:" + port + "/api/proxmox/nodes/pve1/vms"))
                .header("Cookie", "PM_SESSION=abc")
                .header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString("{invalid")).build();
        HttpResponse<String> r = client.send(req, HttpResponse.BodyHandlers.ofString());
        assertEquals(400, r.statusCode());
    }

    @Test
    void lifecycleReturns202WithUpid() throws Exception {
        when(vms.lifecycle(any(), eq(100), eq("start"))).thenReturn("UPID:pve1:1");
        HttpRequest req = HttpRequest.newBuilder(URI.create("http://127.0.0.1:" + port + "/api/proxmox/vms/100/start"))
                .header("Cookie", "PM_SESSION=abc")
                .POST(HttpRequest.BodyPublishers.noBody()).build();
        HttpResponse<String> r = client.send(req, HttpResponse.BodyHandlers.ofString());
        assertEquals(202, r.statusCode());
        assertTrue(r.body().contains("UPID:pve1:1"));
    }
}
