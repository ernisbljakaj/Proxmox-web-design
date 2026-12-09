package com.proxmox.manager.websocket;

import com.proxmox.manager.config.AppConfig;
import com.proxmox.manager.model.Principal;
import com.proxmox.manager.proxmox.ProxmoxAuthProvider;
import com.proxmox.manager.proxmox.ProxmoxConsoleClient;
import com.proxmox.manager.proxmox.ProxmoxCredentials;
import com.proxmox.manager.util.Validation;
import io.javalin.websocket.WsBinaryMessageContext;
import io.javalin.websocket.WsCloseContext;
import io.javalin.websocket.WsConfig;
import io.javalin.websocket.WsConnectContext;
import io.javalin.websocket.WsContext;
import io.javalin.websocket.WsErrorContext;
import io.javalin.websocket.WsMessageContext;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.ByteArrayOutputStream;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.WebSocket;
import java.nio.ByteBuffer;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionStage;

/**
 * Bidirectional VNC WebSocket proxy. The ticket is verified by Proxmox at the upstream upgrade
 * (vncticket query param + the user's API token header). After the upgrade, raw RFB bytes flow
 * unchanged in both directions. Fragmented upstream frames are reassembled because pveproxy
 * rejects fragmented frames.
 */
public class VncWebSocketProxy {
    private static final Logger log = LoggerFactory.getLogger(VncWebSocketProxy.class);
    private final AppConfig cfg;
    private final HttpClient http;
    private final ProxmoxConsoleClient console;

    public VncWebSocketProxy(AppConfig cfg, HttpClient http, ProxmoxConsoleClient console) {
        this.cfg = cfg; this.http = http; this.console = console;
    }

    public void configure(WsConfig ws) {
        ws.onConnect(this::onConnect);
        ws.onMessage(this::onText);
        ws.onBinaryMessage(this::onBinary);
        ws.onClose(this::onClose);
        ws.onError(this::onError);
    }

    private void onConnect(WsConnectContext ctx) {
        Principal p = ctx.attribute("principal");
        if (p == null) { ctx.closeSession(1008, "Unauthorized"); return; }
        try {
            int vmid = Validation.vmid(ctx.pathParam("vmid"));
            String node = Validation.node(ctx.queryParam("node"));
            int port = Validation.vncPort(ctx.queryParam("port"));
            String ticket = Validation.ticket(ctx.queryParam("ticket"));
            String url = console.websocketUrl(node, vmid, port, ticket);
            ProxySession session = new ProxySession(ctx);
            ctx.attribute("proxy", session);
            ctx.enableAutomaticPings();
            WebSocket upstream = http.newWebSocketBuilder()
                    .header("Authorization", ProxmoxAuthProvider.header(p.creds()))
                    .connectTimeout(cfg.proxmoxConnectTimeout())
                    .buildAsync(URI.create(url), session)
                    .join();
            session.upstream = upstream;
        } catch (Exception e) {
            log.warn("Console upgrade failed: {}", e.getMessage());
            ctx.closeSession(1011, "Console setup failed");
        }
    }

    private ProxySession session(WsContext ctx) { return ctx.attribute("proxy"); }

    private void onText(WsMessageContext ctx) {
        ProxySession s = session(ctx);
        if (s != null) s.toUpstreamText(ctx.message());
    }

    private void onBinary(WsBinaryMessageContext ctx) {
        ProxySession s = session(ctx);
        if (s == null) return;
        ByteBuffer buf = ctx.data();
        byte[] copy = new byte[buf.remaining()];
        buf.get(copy);
        s.toUpstreamBinary(copy);
    }

    private void onClose(WsCloseContext ctx) {
        ProxySession s = session(ctx);
        if (s != null) s.closeUpstream();
    }

    private void onError(WsErrorContext ctx) {
        ProxySession s = session(ctx);
        if (s != null) s.closeUpstream();
        ctx.closeSession(1011, "Console error");
    }

    /** Per-connection state; also the upstream WebSocket listener. */
    static final class ProxySession implements WebSocket.Listener {
        private final WsContext frontend;
        volatile WebSocket upstream;
        private CompletableFuture<Void> sendChain = CompletableFuture.completedFuture(null);
        private final StringBuilder textBuf = new StringBuilder();
        private final ByteArrayOutputStream binBuf = new ByteArrayOutputStream();

        ProxySession(WsContext frontend) { this.frontend = frontend; }

        @Override
        public void onOpen(WebSocket webSocket) { webSocket.request(Long.MAX_VALUE); }

        @Override
        public CompletionStage<?> onText(WebSocket webSocket, CharSequence data, boolean last) {
            textBuf.append(data);
            if (last) { String msg = textBuf.toString(); textBuf.setLength(0); toFrontendText(msg); }
            return null;
        }

        @Override
        public CompletionStage<?> onBinary(WebSocket webSocket, ByteBuffer data, boolean last) {
            byte[] b = new byte[data.remaining()];
            data.get(b);
            binBuf.writeBytes(b);
            if (last) { byte[] full = binBuf.toByteArray(); binBuf.reset(); toFrontendBinary(full); }
            return null;
        }

        @Override
        public CompletionStage<?> onClose(WebSocket webSocket, int statusCode, String reason) {
            safeCloseFrontend(statusCode, reason);
            return null;
        }

        @Override
        public void onError(WebSocket webSocket, Throwable error) { safeCloseFrontend(1011, "Upstream error"); }

        private void toFrontendText(String msg) {
            synchronized (frontend) { try { frontend.send(msg); } catch (Exception ignore) {} }
        }
        private void toFrontendBinary(byte[] b) {
            synchronized (frontend) { try { frontend.send(ByteBuffer.wrap(b)); } catch (Exception ignore) {} }
        }
        private void safeCloseFrontend(int code, String reason) {
            try { frontend.closeSession(code, reason == null ? "" : reason); } catch (Exception ignore) {}
        }

        synchronized void toUpstreamText(String msg) {
            WebSocket u = upstream; if (u == null) return;
            sendChain = sendChain.thenCompose(v -> u.sendText(msg, true)).thenAccept(w -> {});
        }
        synchronized void toUpstreamBinary(byte[] b) {
            WebSocket u = upstream; if (u == null) return;
            sendChain = sendChain.thenCompose(v -> u.sendBinary(ByteBuffer.wrap(b), true)).thenAccept(w -> {});
        }
        void closeUpstream() {
            WebSocket u = upstream;
            if (u != null) { try { u.sendClose(1000, "closed"); } catch (Exception ignore) { u.abort(); } }
        }
    }
}
