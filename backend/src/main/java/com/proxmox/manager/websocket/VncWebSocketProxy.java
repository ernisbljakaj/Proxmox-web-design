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
import java.util.concurrent.*;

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
    /** Per-connection state; also the upstream WebSocket listener. */
    static final class ProxySession implements WebSocket.Listener {
        private final WsContext frontend;
        private final Logger log = LoggerFactory.getLogger(ProxySession.class);
        volatile WebSocket upstream;

        // 1. Semaphore ensures strictly sequential upstream sends without unbounded CompletableFuture chaining
        private final Semaphore upstreamSendLock = new Semaphore(1);

        // 2. Dedicated single-thread executor serializes frontend sends, preventing I/O thread blocking
        //    while preserving the strict message order required by the RFB (VNC) protocol.
        private final ExecutorService frontendSendExecutor = Executors.newSingleThreadExecutor(r -> {
            Thread t = new Thread(r, "vnc-frontend-send");
            t.setDaemon(true);
            return t;
        });

        private final StringBuilder textBuf = new StringBuilder();
        private final ByteArrayOutputStream binBuf = new ByteArrayOutputStream();

        ProxySession(WsContext frontend) {
            this.frontend = frontend;
        }

        @Override
        public void onOpen(WebSocket webSocket) {
            // Requesting Long.MAX_VALUE is valid, but be aware of backpressure if the frontend is slow.
            webSocket.request(Long.MAX_VALUE);
        }

        @Override
        public CompletionStage<?> onText(WebSocket webSocket, CharSequence data, boolean last) {
            textBuf.append(data);
            if (last) {
                String msg = textBuf.toString();
                textBuf.setLength(0);
                toFrontendText(msg);
            }
            return null; // Returning null is equivalent to a completed CompletionStage per JavaDoc
        }

        @Override
        public CompletionStage<?> onBinary(WebSocket webSocket, ByteBuffer data, boolean last) {
            byte[] b = new byte[data.remaining()];
            data.get(b);
            binBuf.writeBytes(b);
            if (last) {
                byte[] full = binBuf.toByteArray();
                binBuf.reset();
                toFrontendBinary(full);
            }
            return null;
        }

        @Override
        public CompletionStage<?> onClose(WebSocket webSocket, int statusCode, String reason) {
            log.info("Upstream WebSocket closed: {} {}", statusCode, reason);
            safeCloseFrontend(statusCode, reason);
            return null;
        }

        @Override
        public void onError(WebSocket webSocket, Throwable error) {
            log.warn("Upstream WebSocket error", error);
            safeCloseFrontend(1011, "Upstream error");
        }

        private void toFrontendText(String msg) {
            // Offloaded to prevent blocking the upstream HttpClient I/O thread
            frontendSendExecutor.execute(() -> {
                try {
                    frontend.send(msg);
                } catch (Exception e) {
                    log.debug("Frontend send failed (connection likely closed)", e);
                }
            });
        }

        private void toFrontendBinary(byte[] b) {
            frontendSendExecutor.execute(() -> {
                try {
                    frontend.send(ByteBuffer.wrap(b));
                } catch (Exception e) {
                    log.debug("Frontend send failed (connection likely closed)", e);
                }
            });
        }

        private void safeCloseFrontend(int code, String reason) {
            try {
                frontend.closeSession(code, reason == null ? "" : reason);
            } catch (Exception e) {
                log.debug("Failed to close frontend session (may already be closed)", e);
            }
        }

        void toUpstreamText(String msg) {
            WebSocket u = upstream;
            if (u == null || u.isOutputClosed()) return;

            try {
                upstreamSendLock.acquire();
                u.sendText(msg, true).whenComplete((ws, ex) -> {
                    if (ex != null) {
                        log.warn("Upstream text send failed", ex);
                    }
                    upstreamSendLock.release();
                });
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                log.warn("Upstream text send interrupted", e);
            }
        }

        void toUpstreamBinary(byte[] b) {
            WebSocket u = upstream;
            if (u == null || u.isOutputClosed()) return;

            try {
                upstreamSendLock.acquire();
                u.sendBinary(ByteBuffer.wrap(b), true).whenComplete((ws, ex) -> {
                    if (ex != null) {
                        log.warn("Upstream binary send failed", ex);
                    }
                    upstreamSendLock.release();
                });
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                log.warn("Upstream binary send interrupted", e);
            }
        }

        void closeUpstream() {
            WebSocket u = upstream;
            if (u != null) {
                try {
                    u.sendClose(1000, "closed");
                } catch (Exception e) {
                    u.abort();
                }
            }
            // Clean up the executor to prevent thread leaks on session termination
            frontendSendExecutor.shutdownNow();
        }
    }
}
