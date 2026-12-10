package com.proxmox.manager;

import com.proxmox.manager.config.AppConfig;
import com.proxmox.manager.config.DatabaseConfig;
import com.proxmox.manager.controller.*;
import com.proxmox.manager.exception.ApiException;
import com.proxmox.manager.dto.ApiResponse;
import com.proxmox.manager.proxmox.*;
import com.proxmox.manager.repository.*;
import com.proxmox.manager.security.*;
import com.proxmox.manager.service.*;
import com.proxmox.manager.websocket.VncWebSocketProxy;
import com.zaxxer.hikari.HikariDataSource;
import io.javalin.Javalin;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import javax.net.ssl.SSLContext;
import javax.net.ssl.TrustManager;
import javax.net.ssl.X509TrustManager;
import java.security.cert.X509Certificate;

import java.net.http.HttpClient;
import java.time.Duration;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

public final class Main {
    private static final Logger log = LoggerFactory.getLogger(Main.class);

    public static void main(String[] args) {
        AppConfig cfg = AppConfig.load();
        HikariDataSource ds = DatabaseConfig.dataSource(cfg);

        UserRepository users = new UserRepository(ds);
        TokenRepository tokens = new TokenRepository(ds);
        SessionRepository sessions = new SessionRepository(ds);

        SessionService sessionService = new SessionService(sessions, cfg);
        AuthService authService = new AuthService(users, tokens, new PasswordVerifier(), sessionService);
        AuthorizationService authz = new AuthorizationService(users, tokens, sessionService);

        // Create a trust-all SSL context for Proxmox's self-signed certificate
        TrustManager[] trustAllCerts = new TrustManager[]{
                new X509TrustManager() {
                    public X509Certificate[] getAcceptedIssuers() { return new X509Certificate[0]; }
                    public void checkClientTrusted(X509Certificate[] certs, String authType) {}
                    public void checkServerTrusted(X509Certificate[] certs, String authType) {}
                }
        };

        SSLContext sslContext;
        try {
            sslContext = SSLContext.getInstance("TLS");
            sslContext.init(null, trustAllCerts, new java.security.SecureRandom());
        } catch (Exception e) {
            throw new RuntimeException("Failed to initialize SSL context", e);
        }

        // Build the client with the custom SSL context
        HttpClient http = HttpClient.newBuilder()
                .sslContext(sslContext) // <-- THIS FIXES THE 502 ERROR
                .connectTimeout(cfg.proxmoxConnectTimeout())
                .build();
        ProxmoxApiClient api = new ProxmoxApiClient(cfg, http);
        ProxmoxNodeClient nodeClient = new ProxmoxNodeClient(api);
        ProxmoxVmClient vmClient = new ProxmoxVmClient(api);
        ProxmoxTaskClient taskClient = new ProxmoxTaskClient(api);
        ProxmoxConsoleClient consoleClient = new ProxmoxConsoleClient(api, cfg);

        NodeService nodeService = new NodeService(nodeClient);
        VmService vmService = new VmService(vmClient, nodeClient, taskClient);
        ConsoleService consoleService = new ConsoleService(vmService, consoleClient);

        AuthenticationMiddleware authMw = new AuthenticationMiddleware(authz);
        VncWebSocketProxy proxy = new VncWebSocketProxy(cfg, http, consoleClient);

        Javalin app = createApp(cfg, authService, sessionService, authz, nodeService, vmService,
                consoleService, users, authMw, proxy);

        var cleaner = Executors.newSingleThreadScheduledExecutor(r -> {
            Thread t = new Thread(r, "session-cleaner"); t.setDaemon(true); return t;
        });
        cleaner.scheduleAtFixedRate(sessionService::purgeExpired, 1, 60, TimeUnit.MINUTES);

        Runtime.getRuntime().addShutdownHook(new Thread(() -> {
            app.stop(); cleaner.shutdownNow(); ds.close();
        }));

        app.start(cfg.appHost(), cfg.appPort());
        log.info("proxmox-manager-backend listening on {}:{}", cfg.appHost(), cfg.appPort());
    }

    /** Wires routes. Exposed so tests can build the app with mocked services. */
    public static Javalin createApp(AppConfig cfg, AuthService auth, SessionService sessions,
                                    AuthorizationService authz, NodeService nodes, VmService vms,
                                    ConsoleService console, UserRepository users,
                                    AuthenticationMiddleware authMw, VncWebSocketProxy proxy) {
        AuthController authController = new AuthController(auth, sessions, cfg);
        UserController userController = new UserController(users);
        NodeController nodeController = new NodeController(nodes);
        VmController vmController = new VmController(vms);
        ConsoleController consoleController = new ConsoleController(console);

        return Javalin.create(config -> {
            config.concurrency.useVirtualThreads = true;
            config.jetty.modifyWebSocketServletFactory(f -> {
                f.setIdleTimeout(Duration.ofMinutes(30));
                f.setMaxBinaryMessageSize(262144);
                f.setMaxTextMessageSize(262144);
            });

            config.routes.exception(ApiException.class, (e, ctx) ->
                    ctx.status(e.status()).json(ApiResponse.error(e.code(), e.getMessage())));
            config.routes.exception(Exception.class, (e, ctx) -> {
                log.error("Unhandled error", e);
                ctx.status(500).json(ApiResponse.error("INTERNAL_ERROR", "Internal backend error"));
            });
            config.routes.error(404, ctx ->
                    ctx.status(404).json(ApiResponse.error("NOT_FOUND", "Resource not found")));

            config.routes.before("/api/*", authMw);
            config.routes.before("/api/users", new AuthorizationMiddleware("admin"));

            config.routes.post("/api/auth/login", authController::login);
            config.routes.post("/api/auth/logout", authController::logout);
            config.routes.get("/api/auth/me", authController::me);

            config.routes.get("/api/users/me", userController::me);
            config.routes.get("/api/users", userController::list);

            config.routes.get("/api/proxmox/nodes", nodeController::list);
            config.routes.get("/api/proxmox/nodes/{node}", nodeController::status);
            config.routes.get("/api/proxmox/nodes/{node}/vms", vmController::listByNode);
            config.routes.post("/api/proxmox/nodes/{node}/vms", vmController::create);
            config.routes.get("/api/proxmox/nodes/{node}/tasks/{upid}/status", vmController::taskStatus);
            config.routes.get("/api/proxmox/nodes/{node}/tasks/{upid}/log", vmController::taskLog);

            config.routes.get("/api/proxmox/vms", vmController::listAll);
            config.routes.get("/api/proxmox/vms/{vmid}", vmController::get);
            config.routes.get("/api/proxmox/vms/{vmid}/status", vmController::status);
            config.routes.get("/api/proxmox/vms/{vmid}/config", vmController::config);

            config.routes.post("/api/proxmox/vms/{vmid}/start", vmController::start);
            config.routes.post("/api/proxmox/vms/{vmid}/shutdown", vmController::shutdown);
            config.routes.post("/api/proxmox/vms/{vmid}/stop", vmController::stop);
            config.routes.post("/api/proxmox/vms/{vmid}/reboot", vmController::reboot);
            config.routes.post("/api/proxmox/vms/{vmid}/reset", vmController::reset);
            config.routes.post("/api/proxmox/vms/{vmid}/suspend", vmController::suspend);
            config.routes.post("/api/proxmox/vms/{vmid}/resume", vmController::resume);

            config.routes.delete("/api/proxmox/vms/{vmid}", vmController::delete);
            config.routes.post("/api/proxmox/vms/{vmid}/clone", vmController::clone);
            config.routes.put("/api/proxmox/vms/{vmid}/config", vmController::updateConfig);
            config.routes.put("/api/proxmox/vms/{vmid}/resize", vmController::resize);
            config.routes.post("/api/proxmox/vms/{vmid}/migrate", vmController::migrate);

            config.routes.post("/api/proxmox/vms/{vmid}/console", consoleController::createTicket);
            if (proxy != null) {
                config.routes.wsBeforeUpgrade("/api/proxmox/vms/{vmid}/console/ws", authMw);
                config.routes.ws("/api/proxmox/vms/{vmid}/console/ws", proxy::configure);
            }
        });
    }
}
