package com.akmadnudin.gateway;

import org.springframework.boot.autoconfigure.condition.ConditionalOnWebApplication;
import jakarta.servlet.http.HttpServletRequest;
import java.util.*;
import org.springframework.http.*;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.bind.annotation.*;

@RestController
@ConditionalOnWebApplication
final class MailApi {
    private final Webhook webhook;
    private final Letters letters;
    private final JdbcTemplate db;
    private final TransactionTemplate transaction;
    private final Profiles profiles;
    private final Relay relay;

    MailApi(Webhook webhook, Letters letters, JdbcTemplate db, TransactionTemplate transaction,
            Profiles profiles, Relay relay) {
        this.webhook = webhook;
        this.letters = letters;
        this.db = db;
        this.transaction = transaction;
        this.profiles = profiles;
        this.relay = relay;
    }

    @PostMapping(path = "/api/v1/send-otp", produces = MediaType.APPLICATION_JSON_VALUE)
    ResponseEntity<?> send(HttpServletRequest request) {
        try {
            if (request.getContentType() == null ||
                    !MediaType.APPLICATION_JSON.isCompatibleWith(MediaType.parseMediaType(request.getContentType())))
                return error(415);
            byte[] body = request.getInputStream().readNBytes(65537);
            if (body.length > 65536) return error(413);
            String id = request.getHeader("webhook-id");
            if (!webhook.valid(id, request.getHeader("webhook-timestamp"),
                    request.getHeader("webhook-signature"), body)) return error(401);
            List<Letter> messages;
            try {
                messages = letters.parse(body);
            } catch (RuntimeException ignored) {
                return error(400);
            }
            String state = transaction.execute(status -> claim(id));
            if ("sent".equals(state)) return ResponseEntity.ok(Map.of());
            if ("limited".equals(state)) return error(429);
            if (!"new".equals(state)) return error(409);

            // The claim commits before SMTP. A crash or lost DATA reply must never allow a resend.
            try {
                relay.send(profiles.current(), messages);
            } catch (Exception ignored) {
                db.update("UPDATE hook_receipt SET state='failed' WHERE event_id=?", id);
                return error(502);
            }
            db.update("UPDATE hook_receipt SET state='sent' WHERE event_id=?", id);
            return ResponseEntity.ok(Map.of());
        } catch (Exception ignored) {
            return error(500);
        }
    }

    private String claim(String id) {
        db.execute("SELECT pg_advisory_xact_lock(83276155)");
        db.update("DELETE FROM hook_receipt WHERE created_at < now() - interval '24 hours'");
        var existing = db.queryForList("SELECT state FROM hook_receipt WHERE event_id=?", String.class, id);
        if (!existing.isEmpty()) return existing.getFirst();
        if (db.queryForObject("""
                SELECT count(*) FROM hook_receipt WHERE created_at >= now() - interval '1 minute'
                """, Integer.class) >= 60) return "limited";
        db.update("INSERT INTO hook_receipt(event_id,state) VALUES (?, 'claimed')", id);
        return "new";
    }

    private ResponseEntity<?> error(int code) {
        return ResponseEntity.status(code).body(Map.of("error",
                Map.of("http_code", code, "message", "Email delivery request failed")));
    }
}
