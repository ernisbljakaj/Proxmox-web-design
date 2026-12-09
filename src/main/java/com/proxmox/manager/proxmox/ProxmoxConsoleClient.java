package com.proxmox.manager.proxmox;

import com.fasterxml.jackson.databind.JsonNode;
import com.proxmox.manager.config.AppConfig;

import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public class ProxmoxConsoleClient {
    private static final Pattern PASSWORD_TICKET = Pattern.compile("^(.{8}):(PVEVNC:.*)$", Pattern.DOTALL);
    private final ProxmoxApiClient api;
    private final AppConfig cfg;

    public ProxmoxConsoleClient(ProxmoxApiClient api, AppConfig cfg) { this.api = api; this.cfg = cfg; }

    public ConsoleTicket createVncProxy(ProxmoxCredentials c, String node, int vmid) {
        JsonNode d = api.post("/nodes/" + ProxmoxApiClient.enc(node) + "/qemu/" + vmid + "/vncproxy",
                Map.of("websocket", 1), c);
        String ticket = d.path("ticket").asText();
        int port = d.path("port").asInt();
        String password = d.hasNonNull("password") ? d.get("password").asText() : derivePassword(ticket);
        return new ConsoleTicket(node, vmid, port, ticket, password, websocketUrl(node, vmid, port, ticket));
    }

    public String websocketUrl(String node, int vmid, int port, String ticket) {
        String scheme = "https".equalsIgnoreCase(cfg.proxmoxScheme()) ? "wss" : "ws";
        return scheme + "://" + cfg.proxmoxHost() + ":" + cfg.proxmoxPort() + "/api2/json"
                + "/nodes/" + ProxmoxApiClient.enc(node) + "/qemu/" + vmid + "/vncwebsocket"
                + "?port=" + port + "&vncticket=" + ProxmoxApiClient.enc(ticket);
    }

    /** Modern PVE returns password explicitly; older PVE used the ticket itself as the VNC password. */
    public static String derivePassword(String ticket) {
        Matcher m = PASSWORD_TICKET.matcher(ticket);
        return m.matches() ? m.group(1) : ticket;
    }
}
