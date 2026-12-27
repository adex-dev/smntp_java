package com.akmadnudin.gateway;

import org.springframework.boot.autoconfigure.condition.ConditionalOnWebApplication;
import java.net.URI;
import java.net.URLEncoder;
import java.util.List;
import static java.nio.charset.StandardCharsets.UTF_8;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.web.util.HtmlUtils;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

record Letter(String to, String subject, String text, String html) {
    @Override public String toString() { return "Letter[redacted]"; }
}

@Component
@ConditionalOnWebApplication
final class Letters {
    private final ObjectMapper json;
    private final String verify;

    Letters(ObjectMapper json, @Value("${SUPABASE_URL:}") String origin) {
        this.json = json;
        if (!origin.isBlank()) {
            URI uri = URI.create(origin);
            Guard.require("https".equals(uri.getScheme()) && uri.getHost() != null &&
                    uri.getRawAuthority().equals(uri.getHost()) && origin.matches("https://[a-zA-Z0-9.-]+/?"));
        }
        verify = origin.isBlank() ? "" : origin.replaceFirst("/$", "") + "/auth/v1/verify";
    }

    List<Letter> parse(byte[] bytes) {
        JsonNode root = json.readTree(bytes);
        var user = root.path("user");
        var data = root.path("email_data");
        String type = field(data, "email_action_type");
        String email = field(user, "email");
        String token = field(data, "token");
        String hash = field(data, "token_hash");
        String redirect = field(data, "redirect_to");
        if (type.equals("email_change")) {
            String next = field(user, "new_email");
            String newToken = field(data, "token_new");
            String newHash = field(data, "token_hash_new");
            if (!newHash.isEmpty()) {
                return List.of(render(email, type, token, newHash, redirect),
                        render(next, type, newToken, hash, redirect));
            }
            return List.of(render(next, type, newToken.isEmpty() ? token : newToken, hash, redirect));
        }
        return List.of(render(email, type, token, hash, redirect));
    }

    private static String field(JsonNode parent, String key) {
        var node = parent.path(key);
        if (node.isMissingNode() || node.isNull()) return "";
        Guard.require(node.isString());
        return node.asString();
    }

    private Letter render(String address, String type, String code, String hash, String redirect) {
        String subject = switch (type) {
            case "email", "email_otp", "otp" -> "Kode masuk Anda";
            case "signup" -> "Konfirmasi pendaftaran";
            case "recovery" -> "Atur ulang kata sandi";
            case "magiclink" -> "Tautan masuk";
            case "email_change" -> "Konfirmasi perubahan email";
            case "reauthentication" -> "Konfirmasi ulang identitas";
            case "invite" -> "Terima undangan akun";
            default -> throw new IllegalArgumentException();
        };
        Guard.email(address);
        String text = subject + "\n\n";
        String html = "<h1>" + subject + "</h1>";
        if (!code.isEmpty()) {
            String value = Guard.required(code, 256);
            text += "Kode sekali pakai Anda: " + value + "\n";
            html += "<p>Kode sekali pakai Anda: <strong>" + HtmlUtils.htmlEscape(value) + "</strong></p>";
        }
        if (!verify.isEmpty() && !hash.isBlank() && !type.equals("reauthentication")) {
            String action = switch (type) {
                case "otp", "email_otp" -> "email";
                default -> type;
            };
            String link = verify + "?token=" + URLEncoder.encode(hash, UTF_8) + "&type=" + action;
            if (!redirect.isEmpty()) link += "&redirect_to=" + URLEncoder.encode(redirect, UTF_8);
            text += subject + ": " + link + "\n";
            html += "<p><a href=\"" + HtmlUtils.htmlEscape(link) + "\">" + subject + "</a></p>";
        } else {
            Guard.require(!code.isBlank());
        }
        String note = "Jika Anda tidak meminta email ini, abaikan pesan ini. Jangan bagikan kode Anda.";
        return new Letter(address, subject, text + "\n" + note, "<html lang=\"id\"><body>" + html +
                "<p>" + note + "</p></body></html>");
    }
}
