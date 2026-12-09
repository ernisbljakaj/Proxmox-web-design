package com.proxmox.manager.util;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.proxmox.manager.exception.ApiException;
import io.javalin.http.Context;

public final class Json {
    public static final ObjectMapper MAPPER = new ObjectMapper();
    private Json() {}

    public static <T> T body(Context ctx, Class<T> clazz) {
        try {
            return ctx.bodyAsClass(clazz);
        } catch (Exception e) {
            throw new ApiException(400, "INVALID_BODY", "Malformed request body");
        }
    }

    public static JsonNode parse(String s) {
        try {
            return MAPPER.readTree(s);
        } catch (Exception e) {
            throw new ApiException(400, "INVALID_BODY", "Malformed JSON");
        }
    }
}
