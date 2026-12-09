package com.proxmox.manager;

import com.fasterxml.jackson.databind.JsonNode;
import com.proxmox.manager.config.AppConfig;
import com.proxmox.manager.exception.ProxmoxException;
import com.proxmox.manager.proxmox.ProxmoxApiClient;
import com.proxmox.manager.proxmox.ProxmoxCredentials;
import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.net.http.HttpTimeoutException;
import java.time.Duration;
import java.util.Map;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

class ProxmoxApiClientTest {
    private HttpServer server;
    private final ProxmoxCredentials creds = new ProxmoxCredentials("testuser@pve", "tok", "secret");
    private final AtomicReference<String> method = new AtomicReference<>();
    private final AtomicReference<String> auth = new AtomicReference<>();

    private ProxmoxApiClient start(int status, String body) throws Exception {
        server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/", ex -> {
            method.set(ex.getRequestMethod());
            auth.set(ex.getRequestHeaders().getFirst("Authorization"));
            byte[] b = body.getBytes();
            ex.getResponseHeaders().add("Content-Type", "application/json");
            ex.sendResponseHeaders(status, b.length);
            try (OutputStream os = ex.getResponseBody()) { os.write(b); }
        });
        server.start();
        int port = server.getAddress().getPort();
        AppConfig cfg = new AppConfig("0.0.0.0", 8080, "h", 3306, "db", "u", "p",
                "127.0.0.1", port, "http", Duration.ofSeconds(2), Duration.ofSeconds(5), 60);
        return new ProxmoxApiClient(cfg, HttpClient.newHttpClient());
    }

    @AfterEach
    void stop() { if (server != null) server.stop(0); }

    @Test
    void getReturnsDataAndSendsToken() throws Exception {
        ProxmoxApiClient api = start(200, "{\"data\":{\"ok\":true}}");
        JsonNode d = api.get("/nodes", Map.of(), creds);
        assertTrue(d.path("ok").asBoolean());
        assertEquals("GET", method.get());
        assertEquals("PVEAPIToken=testuser@pve!tok=secret", auth.get());
    }

    @Test
    void postPutDeleteUseCorrectMethods() throws Exception {
        ProxmoxApiClient api = start(200, "{\"data\":\"UPID:x\"}");
        assertEquals("UPID:x", api.post("/nodes/pve/qemu", Map.of("vmid", 100), creds).asText());
        assertEquals("POST", method.get());
        api.put("/nodes/pve/qemu/100/config", Map.of("memory", 2048), creds);
        assertEquals("PUT", method.get());
        api.delete("/nodes/pve/qemu/100", creds);
        assertEquals("DELETE", method.get());
    }

    @Test
    void permissionDeniedMapsTo403() throws Exception {
        ProxmoxApiClient api = start(403, "{\"message\":\"permission denied\"}");
        ProxmoxException e = assertThrows(ProxmoxException.class, () -> api.get("/nodes", Map.of(), creds));
        assertEquals(403, e.status());
    }

    @Test
    void serverErrorMapsTo502() throws Exception {
        ProxmoxApiClient api = start(500, "{\"message\":\"boom\"}");
        ProxmoxException e = assertThrows(ProxmoxException.class, () -> api.get("/nodes", Map.of(), creds));
        assertEquals(502, e.status());
    }

    @Test
    @SuppressWarnings("unchecked")
    void timeoutMapsTo504() throws Exception {
        HttpClient http = mock(HttpClient.class);
        when(http.send(any(HttpRequest.class), any(HttpResponse.BodyHandler.class)))
                .thenThrow(new HttpTimeoutException("timeout"));
        AppConfig cfg = new AppConfig("0.0.0.0", 8080, "h", 3306, "db", "u", "p",
                "127.0.0.1", 8006, "http", Duration.ofSeconds(1), Duration.ofSeconds(1), 60);
        ProxmoxApiClient api = new ProxmoxApiClient(cfg, http);
        ProxmoxException e = assertThrows(ProxmoxException.class, () -> api.get("/nodes", Map.of(), creds));
        assertEquals(504, e.status());
    }
}
