package com.akmadnudin.gateway;

import static java.nio.charset.StandardCharsets.UTF_8;

import jakarta.servlet.http.HttpServletRequest;
import java.io.IOException;
import java.security.MessageDigest;
import java.util.*;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnWebApplication;
import org.springframework.dao.DataAccessException;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.http.*;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RestController;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

@RestController
@ConditionalOnWebApplication
final class ProfileApi {
    private static final int MAX_BYTES = 65536;
    private static final Set<String> FIELDS = Set.of("name", "host", "port", "username", "password",
            "encryption_type", "sender_email", "sender_name", "reply_to", "auth_enabled", "is_active", "is_default");
    private final Profiles profiles;
    private final ObjectMapper json;
    private final byte[] authorization;
    private final Set<String> endpoints = new HashSet<>();

    ProfileApi(Profiles profiles, ObjectMapper json,
               @Value("${SMTP_PROFILE_ADMIN_TOKEN:}") String token,
               @Value("${SMTP_PROFILE_ALLOWED_ENDPOINTS:}") String allowed) {
        this.profiles = profiles;
        this.json = json;
        authorization = token.matches("[a-fA-F0-9]{64}") ? ("Bearer " + token).getBytes(UTF_8) : null;
        for (String entry : allowed.split(",")) {
            if (!entry.isBlank()) endpoints.add(entry.strip().toLowerCase(Locale.ROOT));
        }
    }

    @PostMapping(path = "/api/v1/smtp-profiles", produces = MediaType.APPLICATION_JSON_VALUE)
    ResponseEntity<?> create(HttpServletRequest request) {
        if (authorization == null || endpoints.isEmpty()) return error(404, "Profile API disabled");
        String header = request.getHeader(HttpHeaders.AUTHORIZATION);
        if (header == null || !MessageDigest.isEqual(authorization, header.getBytes(UTF_8))) {
            return ResponseEntity.status(401).header(HttpHeaders.WWW_AUTHENTICATE, "Bearer")
                    .body(Map.of("error", "Unauthorized"));
        }
        try {
            if (request.getContentType() == null ||
                    !MediaType.APPLICATION_JSON.isCompatibleWith(MediaType.parseMediaType(request.getContentType())))
                return error(415, "Expected application/json");
            byte[] body = request.getInputStream().readNBytes(MAX_BYTES + 1);
            try {
                if (body.length > MAX_BYTES) return error(413, "Request too large");
                return register(json.readTree(body));
            } finally {
                Arrays.fill(body, (byte) 0);
            }
        } catch (JacksonException | IOException | IllegalArgumentException ignored) {
            return error(400, "Invalid SMTP profile");
        } catch (DuplicateKeyException ignored) {
            return error(409, "Profile name already exists");
        } catch (DataAccessException | IllegalStateException ignored) {
            return error(500, "Could not save profile");
        }
    }

    private ResponseEntity<?> register(JsonNode input) {
        Guard.require(input != null && input.isObject() && FIELDS.containsAll(input.propertyNames()));
        JsonNode port = input.path("port");
        Guard.require(port.isInt());
        boolean auth = flag(input, "auth_enabled", true);
        boolean active = flag(input, "is_active", true);
        boolean makeDefault = flag(input, "is_default", false);
        Profile profile = new Profile(UUID.randomUUID(), field(input, "name"), field(input, "host"),
                port.intValue(), field(input, "username"), null, auth, field(input, "encryption_type"),
                field(input, "sender_email"), field(input, "sender_name"), field(input, "reply_to"));
        if (!endpoints.contains(profile.host().toLowerCase(Locale.ROOT) + ":" + profile.port()))
            return error(403, "SMTP endpoint not allowed");
        String secret = field(input, "password");
        if (auth) {
            Guard.require(secret != null && !secret.isBlank() && secret.chars().noneMatch(Character::isISOControl));
        } else {
            Guard.require(secret == null);
        }
        char[] password = auth ? secret.toCharArray() : new char[0];
        try {
            profiles.save(profile, password, active, makeDefault);
        } finally {
            Arrays.fill(password, '\0');
        }
        return ResponseEntity.status(201).cacheControl(CacheControl.noStore()).body(Map.of(
                "id", profile.id(), "name", profile.name(), "is_active", active, "is_default", makeDefault));
    }

    private static boolean flag(JsonNode input, String name, boolean fallback) {
        JsonNode node = input.path(name);
        if (node.isMissingNode()) return fallback;
        Guard.require(node.isBoolean());
        return node.asBoolean();
    }

    private static String field(JsonNode input, String name) {
        JsonNode node = input.path(name);
        if (node.isNull() || node.isMissingNode()) return null;
        Guard.require(node.isString());
        return node.asString();
    }

    private static ResponseEntity<?> error(int code, String message) {
        return ResponseEntity.status(code).body(Map.of("error", message));
    }
}
