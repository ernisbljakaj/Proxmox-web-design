package com.proxmox.manager.proxmox;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.NullNode;
import com.proxmox.manager.config.AppConfig;
import com.proxmox.manager.exception.ProxmoxException;
import com.proxmox.manager.util.Json;

import java.io.IOException;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.net.http.HttpTimeoutException;
import java.nio.charset.StandardCharsets;
import java.util.Map;
import java.util.stream.Collectors;

/** Reusable Proxmox REST client. Always uses the calling user's token; never a global admin token. */
public class ProxmoxApiClient {
    private final AppConfig cfg;
    private final HttpClient http;
    private final String base;

    public ProxmoxApiClient(AppConfig cfg, HttpClient http) {
        this.cfg = cfg;
        this.http = http;
        this.base = cfg.proxmoxScheme() + "://" + cfg.proxmoxHost() + ":" + cfg.proxmoxPort() + "/api2/json";
    }

    public JsonNode get(String path, Map<String, String> query, ProxmoxCredentials c) {
        return send("GET", path, query, null, c);
    }
    public JsonNode post(String path, Map<String, Object> form, ProxmoxCredentials c) {
        return send("POST", path, Map.of(), form, c);
    }
    public JsonNode put(String path, Map<String, Object> form, ProxmoxCredentials c) {
        return send("PUT", path, Map.of(), form, c);
    }
    public JsonNode delete(String path, ProxmoxCredentials c) {
        return send("DELETE", path, Map.of(), null, c);
    }

    private JsonNode send(String method, String path, Map<String, String> query,
                          Map<String, Object> form, ProxmoxCredentials c) {
        URI uri = URI.create(base + path + query(query));
        HttpRequest.Builder b = HttpRequest.newBuilder(uri)
                .timeout(cfg.proxmoxRequestTimeout())
                .header("Authorization", ProxmoxAuthProvider.header(c))
                .header("Accept", "application/json");
        if (form != null) {
            b.header("Content-Type", "application/x-www-form-urlencoded");
            b.method(method, HttpRequest.BodyPublishers.ofString(encodeForm(form)));
        } else {
            b.method(method, HttpRequest.BodyPublishers.noBody());
        }
        try {
            HttpResponse<String> resp = http.send(b.build(), HttpResponse.BodyHandlers.ofString());
            return handle(resp);
        } catch (HttpTimeoutException e) {
            throw new ProxmoxException(504, "PROXMOX_TIMEOUT", "Proxmox API request timed out");
        } catch (IOException e) {
            throw new ProxmoxException(502, "PROXMOX_API_ERROR", "Unable to reach Proxmox API");
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new ProxmoxException(502, "PROXMOX_API_ERROR", "Interrupted while calling Proxmox API");
        }
    }

    private JsonNode handle(HttpResponse<String> resp) {
        int sc = resp.statusCode();
        String body = resp.body();
        JsonNode root = null;
        try { if (body != null && !body.isBlank()) root = Json.MAPPER.readTree(body); }
        catch (Exception ignore) { /* non-JSON body */ }
        if (sc >= 200 && sc < 300)
            return root == null ? NullNode.instance : root.path("data");
        throw ProxmoxException.fromUpstream(sc, extractError(root, body));
    }

    private static String extractError(JsonNode root, String body) {
        if (root != null) {
            if (root.hasNonNull("message")) return root.get("message").asText();
            if (root.hasNonNull("errors")) return root.get("errors").toString();
        }
        return "Proxmox API error" + (body == null || body.isBlank() ? "" : ": " + body);
    }

    public static String enc(String s) {
        return URLEncoder.encode(s, StandardCharsets.UTF_8).replace("+", "%20");
    }

    private static String query(Map<String, String> q) {
        if (q == null || q.isEmpty()) return "";
        return "?" + q.entrySet().stream()
                .map(e -> enc(e.getKey()) + "=" + enc(e.getValue()))
                .collect(Collectors.joining("&"));
    }

    private static String encodeForm(Map<String, Object> form) {
        return form.entrySet().stream()
                .filter(e -> e.getValue() != null)
                .map(e -> enc(e.getKey()) + "=" + enc(stringify(e.getValue())))
                .collect(Collectors.joining("&"));
    }

    private static String stringify(Object v) {
        if (v instanceof Boolean b) return b ? "1" : "0";
        return String.valueOf(v);
    }
}
