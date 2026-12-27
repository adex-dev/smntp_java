package com.akmadnudin.gateway;

import java.io.Console;
import java.nio.ByteBuffer;
import java.nio.CharBuffer;
import java.util.*;
import static java.nio.charset.StandardCharsets.UTF_8;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

record Profile(UUID id, String name, String host, int port, String username, String encrypted,
               boolean auth, String encryption, String sender, String display, String reply) {
    Profile {
        Objects.requireNonNull(id);
        name = Guard.required(name, 100);
        host = Guard.required(host, 255);
        Guard.require(host.matches("[a-zA-Z0-9.-]+") && port > 0 && port <= 65535);
        if (auth) username = Guard.required(username, 255);
        else Guard.require(username == null && encrypted == null);
        Guard.require(encryption != null && Set.of("STARTTLS", "SSL_TLS").contains(encryption));
        sender = Guard.email(sender);
        if (display != null) display = Guard.label(display, 150);
        if (reply != null) reply = Guard.email(reply);
    }

    // Bind the secret to its destination. Changing hosts requires re-encryption.
    String context() {
        return id + ":" + host + ":" + port + ":" + username + ":" + encryption;
    }

    @Override public String toString() { return "Profile[redacted]"; }
}

@Service
class Profiles {
    private final JdbcTemplate db;
    private final CipherBox box;
    private final TransactionTemplate transaction;

    Profiles(JdbcTemplate db, CipherBox box, TransactionTemplate transaction) {
        this.transaction = transaction;
        this.db = db;
        this.box = box;
    }

    Profile current() {
        return db.queryForObject("""
                SELECT * FROM smtp_profile WHERE is_active AND is_default
                """, (row, n) -> new Profile(row.getObject("id", UUID.class), row.getString("name"),
                row.getString("host"), row.getInt("port"), row.getString("username"),
                row.getString("password_encrypted"), row.getBoolean("auth_enabled"),
                row.getString("encryption_type"), row.getString("sender_email"),
                row.getString("sender_name"), row.getString("reply_to")));
    }

    void edit() {
        Console console = Objects.requireNonNull(System.console());
        String name = Guard.required(console.readLine("Name (unique): "), 100);
        UUID id = db.query("SELECT id FROM smtp_profile WHERE name=?",
                (row, n) -> row.getObject(1, UUID.class), name).stream().findFirst().orElseGet(UUID::randomUUID);
        String host = console.readLine("Host: ");
        int port = Integer.parseInt(console.readLine("Port: "));
        String tls = console.readLine("STARTTLS / SSL_TLS: ");
        String user = console.readLine("Username (blank for no auth, oauth2: prefix for XOAUTH2): ");
        boolean auth = !user.isBlank();
        String sender = console.readLine("Sender email: ");
        String display = console.readLine("Sender name: ");
        String reply = console.readLine("Reply-To (optional): ");
        Profile profile = new Profile(id, name, host, port, auth ? user : null, null,
                auth, tls, sender, display, reply.isBlank() ? null : reply);
        Guard.require("YES".equals(console.readLine("Activate as default? Type YES: ")));
        char[] password = auth ? console.readPassword("SMTP password: ") : new char[0];
        try {
            save(profile, password);
        } finally {
            Arrays.fill(password, '\0');
        }
        console.printf("Saved %s%n", id);
    }

    void save(Profile profile, char[] password) {
        save(profile, password, true, true);
    }

    void save(Profile profile, char[] password, boolean active, boolean makeDefault) {
        Guard.require(active || !makeDefault);
        String encrypted = null;
        if (profile.auth()) {
            Guard.require(password.length > 0 && password.length <= 16384);
            ByteBuffer buffer = UTF_8.encode(CharBuffer.wrap(password));
            byte[] bytes = new byte[buffer.remaining()];
            buffer.get(bytes);
            Arrays.fill(buffer.array(), (byte) 0);
            try {
                encrypted = Base64.getEncoder().encodeToString(box.seal(profile.context(), bytes));
            } finally {
                Arrays.fill(bytes, (byte) 0);
            }
        }
        String ciphertext = encrypted;
        transaction.executeWithoutResult(status -> persist(profile, ciphertext, active, makeDefault));
    }

    private void persist(Profile p, String encrypted, boolean active, boolean makeDefault) {
        db.execute("LOCK TABLE smtp_profile IN SHARE ROW EXCLUSIVE MODE");
        if (makeDefault) {
            db.update("UPDATE smtp_profile SET is_default=false,updated_at=now() WHERE is_default");
        }
        db.update("""
                INSERT INTO smtp_profile(id,name,host,port,username,password_encrypted,auth_enabled,
                    encryption_type,sender_email,sender_name,reply_to,is_active,is_default)
                VALUES (?,?,?,?,?,?,?,?,?,?,?,?,?)
                ON CONFLICT(id) DO UPDATE SET host=excluded.host,port=excluded.port,
                    username=excluded.username,password_encrypted=excluded.password_encrypted,
                    auth_enabled=excluded.auth_enabled,encryption_type=excluded.encryption_type,
                    sender_email=excluded.sender_email,sender_name=excluded.sender_name,
                    reply_to=excluded.reply_to,is_active=excluded.is_active,
                    is_default=excluded.is_default,updated_at=now()
                """, p.id(), p.name(), p.host(), p.port(), p.username(), encrypted, p.auth(),
                p.encryption(), p.sender(), p.display(), p.reply(), active, makeDefault);
    }
}
