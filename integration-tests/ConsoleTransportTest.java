package com.proxmox.manager;

import com.proxmox.manager.config.AppConfig;
import com.proxmox.manager.model.Principal;
import com.proxmox.manager.proxmox.*;
import com.proxmox.manager.security.AuthenticationMiddleware;
import com.proxmox.manager.service.*;
import com.proxmox.manager.util.Json;
import com.proxmox.manager.websocket.VncWebSocketProxy;
import io.javalin.Javalin;
import org.junit.jupiter.api.Test;
import java.net.URI;
import java.net.http.*;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.Map;
import java.util.concurrent.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class ConsoleTransportTest {
    @Test
    void ticketUpgradeAndBinaryRoundTrip() throws Exception {
        String ticket = "abcdefgh:PVEVNC:user@pve:mock+/=%25";
        String route = "/api2/json/nodes/zeus/qemu/802/";
        var upstreamRequest = new CompletableFuture<String>();
        var upstreamClosed = new CompletableFuture<Integer>();
        byte[] banner = "RFB 003.008\n".getBytes(StandardCharsets.US_ASCII);
        var pve = Javalin.create(c -> {
            c.routes.post(route + "vncproxy", ctx -> ctx.json(Map.of("data", Map.of("ticket", ticket, "port", "5900"))));
            c.routes.ws(route + "vncwebsocket", ws -> {
                ws.onConnect(ctx -> {
                    upstreamRequest.complete(ctx.header("Authorization") + " " + ctx.queryParam("vncticket") + " " + ctx.queryParam("port"));
                    ctx.send(ByteBuffer.wrap(banner));
                });
                ws.onBinaryMessage(ctx -> ctx.send(ctx.data()));
                ws.onClose(ctx -> upstreamClosed.complete(ctx.status()));
            });
        }).start("127.0.0.1", 0);

        try (var http = HttpClient.newHttpClient()) {
            var cfg = new AppConfig("127.0.0.1", 0, "", 0, "", "", "", "127.0.0.1", pve.port(),
                    "http", Duration.ofSeconds(2), Duration.ofSeconds(3), 60);
            var creds = new ProxmoxCredentials("user@pve", "token", "mock");
            var auth = mock(AuthorizationService.class);
            when(auth.authenticate("mock")).thenReturn(new Principal(null, creds));
            var vms = mock(VmService.class);
            when(vms.resolveNode(creds, 802)).thenReturn("zeus");
            when(vms.status(creds, 802)).thenReturn(Json.MAPPER.readTree("{\"status\":\"running\"}"));
            var console = new ProxmoxConsoleClient(new ProxmoxApiClient(cfg, http), cfg);
            var app = Main.createApp(cfg, null, null, auth, null, vms, new ConsoleService(vms, console),
                    null, new AuthenticationMiddleware(auth), new VncWebSocketProxy(cfg, http, console)).start("127.0.0.1", 0);
            try {
                String host = "127.0.0.1:" + app.port();
                var req = HttpRequest.newBuilder(URI.create("http://" + host + "/api/proxmox/vms/802/console"))
                        .header("Cookie", "PM_SESSION=mock").POST(HttpRequest.BodyPublishers.noBody()).build();
                var response = http.send(req, HttpResponse.BodyHandlers.ofString());
                assertEquals(200, response.statusCode());
                var data = Json.MAPPER.readTree(response.body()).get("data");
                assertEquals("abcdefgh", data.get("password").asText());
                var uri = URI.create("ws://" + host + data.get("wsUrl").asText());
                var received = new LinkedBlockingQueue<byte[]>();
                var listener = new WebSocket.Listener() {
                    public CompletionStage<?> onBinary(WebSocket ws, ByteBuffer buf, boolean last) {
                        byte[] bytes = new byte[buf.remaining()];
                        buf.get(bytes);
                        received.add(bytes);
                        ws.request(1);
                        return null;
                    }
                };
                var refused = assertThrows(CompletionException.class, () -> http.newWebSocketBuilder().buildAsync(uri, listener).join());
                assertEquals(401, ((WebSocketHandshakeException) refused.getCause()).getResponse().statusCode());
                var socket = http.newWebSocketBuilder().header("Cookie", "PM_SESSION=mock").buildAsync(uri, listener).join();
                try {
                    assertEquals("PVEAPIToken=user@pve!token=mock " + ticket + " 5900", upstreamRequest.get(3, TimeUnit.SECONDS));
                    assertArrayEquals(banner, received.poll(3, TimeUnit.SECONDS));
                    byte[] reply = {0, 13, -1};
                    socket.sendBinary(ByteBuffer.wrap(reply), true).join();
                    assertArrayEquals(reply, received.poll(3, TimeUnit.SECONDS));
                    socket.sendClose(1000, "done").join();
                    assertEquals(1000, upstreamClosed.get(3, TimeUnit.SECONDS));
                } finally { socket.abort(); }
            } finally { app.stop(); }
        } finally { pve.stop(); }
    }
}
