package com.akmadnudin.gateway;

import org.springframework.boot.autoconfigure.condition.ConditionalOnWebApplication;
import java.security.MessageDigest;
import java.time.Instant;
import java.util.Base64;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import static java.nio.charset.StandardCharsets.UTF_8;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

@Component
@ConditionalOnWebApplication
final class Webhook {
    private final SecretKeySpec key;

    Webhook(@Value("${SUPABASE_SEND_EMAIL_HOOK_SECRET:}") String secret) {
        byte[] bytes = Base64.getDecoder().decode(secret.replaceFirst("^(v1,)?whsec_", ""));
        Guard.require(bytes.length >= 16);
        key = new SecretKeySpec(bytes, "HmacSHA256");
        java.util.Arrays.fill(bytes, (byte) 0);
    }

    boolean valid(String id, String timestamp, String signature, byte[] body) {
        if (id == null || !id.matches("[A-Za-z0-9_-]{1,128}") ||
                timestamp == null || !timestamp.matches("[0-9]{1,12}") ||
                signature == null || signature.length() > 2048) return false;
        long skew = Instant.now().getEpochSecond() - Long.parseLong(timestamp);
        if (skew < -300 || skew > 300) return false;
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(key);
            mac.update((id + "." + timestamp + ".").getBytes(UTF_8));
            byte[] expected = mac.doFinal(body);
            for (String part : signature.split(" ")) {
                if (!part.startsWith("v1,")) continue;
                try {
                    byte[] candidate = Base64.getDecoder().decode(part.substring(3));
                    if (MessageDigest.isEqual(expected, candidate)) return true;
                } catch (IllegalArgumentException ignored) {
                    // Another signature may still match during hook secret rotation.
                }
            }
            return false;
        } catch (Exception ignored) {
            return false;
        }
    }
}
