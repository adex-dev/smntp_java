package com.akmadnudin.gateway;

import java.io.*;
import java.net.*;
import java.net.http.*;
import java.nio.file.*;
import java.security.*;
import java.time.Instant;
import java.util.*;
import java.util.concurrent.*;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import javax.net.SocketFactory;
import javax.net.ssl.*;
import org.junit.jupiter.api.*;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.boot.SpringApplication;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;
import org.springframework.jdbc.core.JdbcTemplate;
import tools.jackson.databind.ObjectMapper;
import static java.nio.charset.StandardCharsets.UTF_8;
import static org.junit.jupiter.api.Assertions.*;

class DeliveryApplicationTest {
    private static final String key = Base64.getEncoder().encodeToString(new SecureRandom().generateSeed(32));
    private static final String body = """
            {"user":{"email":"a@example.test","new_email":"b@example.test"},
            "email_data":{"email_action_type":"signup","token":"123456","token_hash":"abc"}}
            """;
    private static final Letters letters = new Letters(new ObjectMapper(), "https://project.supabase.co");

    @Test void cipher() {
        var box = new CipherBox(key);
        byte[] input = UUID.randomUUID().toString().getBytes(UTF_8);
        var sealed = box.seal("one", input);
        assertFalse(Arrays.equals(sealed, box.seal("one", input)));
        assertArrayEquals(input, box.open("one", sealed));
        assertThrows(IllegalStateException.class, () -> box.open("two", sealed));
        sealed[14] ^= 1;
        assertThrows(IllegalStateException.class, () -> box.open("one", sealed));
    }

    @Test void templatesAndValidation() {
        for (String action : List.of("email", "signup", "magiclink", "invite", "recovery", "reauthentication")) {
            var message = letters.parse(body.replace("signup", action).getBytes(UTF_8)).getFirst();
            assertTrue(message.text().contains("123456"));
            assertTrue(message.html().contains("123456"));
            assertFalse(message.toString().contains("123456"));
            if (!action.equals("reauthentication")) assertTrue(message.text().contains("/auth/v1/verify?token=abc"));
        }
        String change = body.replace("signup", "email_change");
        assertEquals("b@example.test", letters.parse(change.getBytes(UTF_8)).getFirst().to());
        var both = letters.parse(change.replace("\"token\":", """
                "token_new":"xyz","token_hash_new":"def","token":
                """).getBytes(UTF_8));
        assertEquals(2, both.size());
        assertTrue(both.getFirst().text().contains("token=def&"));
        assertTrue(both.getLast().text().contains("token=abc&"));
        assertTrue(both.getLast().html().contains("xyz"));
        assertThrows(IllegalArgumentException.class, () -> letters.parse(body.replace(
                "a@example.test", "a@example.test\\r\\nBcc: a@b.test").getBytes(UTF_8)));
        assertThrows(IllegalArgumentException.class, () -> letters.parse(body.replace(
                "signup", "other").getBytes(UTF_8)));
        assertFalse(letters.parse(body.replace("123456","<script>").getBytes(UTF_8))
                .getFirst().html().contains("<script>"));
    }

    static class Loopback {
        @Bean @Primary
        Relay fakeNetwork(CipherBox box) {
            return new Relay(box, 900, 750, 900) {
                @Override SocketFactory sockets(Profile p) {
                    assertEquals("localhost", p.host());
                    return SocketFactory.getDefault();
                }
            };
        }
    }

    private static HttpResponse<String> post(String url, String id, long skew, String payload, boolean valid)
            throws Exception {
        String time = Long.toString(Instant.now().getEpochSecond() + skew);
        Mac mac = Mac.getInstance("HmacSHA256");
        mac.init(new SecretKeySpec(Base64.getDecoder().decode(key), "HmacSHA256"));
        String signature = Base64.getEncoder().encodeToString(mac.doFinal(
                (id + "." + time + "." + payload).getBytes(UTF_8)));
        var request = HttpRequest.newBuilder(URI.create(url))
                .header("Content-Type", "application/json")
                .header("webhook-id", id).header("webhook-timestamp", time)
                .header("webhook-signature", "v1," + (valid ? signature : "AA=="))
                .POST(HttpRequest.BodyPublishers.ofString(payload)).build();
        return HttpClient.newHttpClient().send(request, HttpResponse.BodyHandlers.ofString());
    }

    private static HttpResponse<String> createProfile(String root, String bearer, String json) throws Exception {
        var request = HttpRequest.newBuilder(URI.create(root + "/api/v1/smtp-profiles"))
                .header("Content-Type", "application/json");
        if (bearer != null) request.header("Authorization", "Bearer " + bearer);
        return HttpClient.newHttpClient().send(request.POST(HttpRequest.BodyPublishers.ofString(json)).build(),
                HttpResponse.BodyHandlers.ofString());
    }

    private static void checkProfileApi(String root, String admin, Profiles profiles, JdbcTemplate db)
            throws Exception {
        String password = UUID.randomUUID().toString();
        String body = """
                {"is_default":true,"name":"mail","host":"smtp.gmail.com","port":587,"encryption_type":"STARTTLS",
                "sender_email":"me@example.test","sender_name":"Team","username":"me@example.test",
                "password":"%s"}
                """.formatted(password);
        assertEquals(401, createProfile(root, null, "{").statusCode());
        assertEquals(401, createProfile(root, key, body).statusCode());
        assertEquals(413, createProfile(root, admin, "x".repeat(65537)).statusCode());
        assertEquals(403, createProfile(root, admin, body.replace("smtp.gmail.com","127.0.0.1")).statusCode());
        assertEquals(403, createProfile(root, admin, body.replace("587","25")).statusCode());
        assertEquals(400, createProfile(root, admin, body.replace("STARTTLS","NONE")).statusCode());
        assertEquals(400, createProfile(root, admin, body.replace(password,"")).statusCode());
        assertEquals(400, createProfile(root, admin, body.replace("Team","Team\\r\\nBcc: bad")).statusCode());
        assertEquals(400, createProfile(root, admin, body.replace("sender_name","password_encrypted")).statusCode());
        var response = createProfile(root, admin, body);
        assertEquals(201, response.statusCode());
        var saved = profiles.current();
        assertTrue(response.body().contains(saved.id().toString()));
        assertFalse(response.body().contains(password));
        assertFalse(response.body().contains(saved.encrypted()));
        assertFalse(response.body().contains("me@example.test"));
        assertFalse(saved.encrypted().contains(password));
        assertArrayEquals(password.getBytes(UTF_8), new CipherBox(key).open(saved.context(),
                Base64.getDecoder().decode(saved.encrypted())));
        assertEquals(201, createProfile(root, admin, body.replace("\"mail\"", "\"second\"")).statusCode());
        assertEquals(409, createProfile(root, admin, body).statusCode());
        assertEquals("second", profiles.current().name());
        String extra = body.replace("\"mail\"", "\"extra\"").replace("\"is_default\":true,", "");
        assertEquals(201, createProfile(root, admin, extra).statusCode());
        assertEquals("second", profiles.current().name());
        assertFalse(db.queryForObject("SELECT is_default FROM smtp_profile WHERE name='extra'", Boolean.class));
        assertEquals(400, createProfile(root, admin, body.replace("\"is_default\":true",
                "\"is_default\":true,\"is_active\":false")).statusCode());
        String unauthenticated = """
                {"name":"private-test","host":"smtp.example.test","port":465,"encryption_type":"SSL_TLS",
                 "auth_enabled":false,"is_active":false,"sender_email":"test@example.test"}
                """;
        assertEquals(201, createProfile(root, admin, unauthenticated).statusCode());
        assertTrue(db.queryForObject("""
                SELECT NOT is_active AND NOT auth_enabled AND password_encrypted IS NULL
                FROM smtp_profile WHERE name='private-test'
                """, Boolean.class));
        assertEquals("second", profiles.current().name());
        assertEquals(1, db.queryForObject("SELECT count(*) FROM smtp_profile WHERE is_default", Integer.class));
    }

    @Test @EnabledIfEnvironmentVariable(named="DELIVERY_TEST_DB", matches="ephemeral")
    void integration(@TempDir Path temp) throws Exception {
        var original = SSLContext.getDefault();
        SSLContext tls = tls(temp);
        SSLContext.setDefault(tls);
        String admin = HexFormat.of().formatHex(new SecureRandom().generateSeed(32));
        var boot = new SpringApplication(DeliveryApplication.class, Loopback.class);
        try (var app = boot.run("--server.port=0", "--SMTP_ENCRYPTION_KEY=" + key,
                "--SUPABASE_SEND_EMAIL_HOOK_SECRET=v1,whsec_" + key,
                "--SMTP_PROFILE_ADMIN_TOKEN=" + admin,
                "--SMTP_PROFILE_ALLOWED_ENDPOINTS=smtp.gmail.com:587,smtp.example.test:465",
                "--SUPABASE_URL=https://project.supabase.co")) {
            String root = "http://127.0.0.1:" + app.getEnvironment().getProperty("local.server.port");
            String url = root + "/api/v1/send-otp";
            var db = app.getBean(JdbcTemplate.class);
            assertEquals(1, db.queryForObject("select count(*) from flyway_schema_history where success", Integer.class));
            var health = HttpClient.newHttpClient().send(HttpRequest.newBuilder(
                    URI.create(root+"/actuator/health")).build(), HttpResponse.BodyHandlers.ofString());
            assertEquals(200, health.statusCode());
            assertTrue(health.body().contains("UP"));
            assertEquals(401, post(url,"bad",0,body,false).statusCode());
            assertEquals(401, post(url,"old",-400,body,true).statusCode());
            assertEquals(401, post(url,"future",400,body,true).statusCode());
            assertEquals(400, post(url,"broken",0,"{",true).statusCode());
            assertEquals(400, post(url,"inject",0,body.replace("signup","other"),true).statusCode());
            assertEquals(413, post(url,"large",0,"x".repeat(65537),true).statusCode());
            var profiles = app.getBean(Profiles.class);
            var first = new Profile(UUID.randomUUID(), "custom", "localhost", 465, null, null,
                    false, "SSL_TLS", "test@example.test", "Test", null);
            profiles.save(first, new char[0]);
            assertFalse(profiles.current().auth());
            assertNull(profiles.current().encrypted());
            var updated = new Profile(first.id(), "custom", "localhost", 587, "test", null,
                    true, "STARTTLS", "test@example.test", "Test", null);
            profiles.save(updated, "replacement".toCharArray());
            assertEquals(587, profiles.current().port());
            assertEquals(1, db.queryForObject("SELECT count(*) FROM smtp_profile", Integer.class));
            checkProfileApi(root, admin, profiles, db);
            for (String mode : List.of("success","auth","timeout","lost","starttls")) {
                boolean upgrade = mode.equals("starttls");
                try (var socket = upgrade ? new ServerSocket(0,1,InetAddress.getByName("127.0.0.1"))
                        : tls.getServerSocketFactory().createServerSocket(0,1,InetAddress.getByName("127.0.0.1"))) {
                    socket.setSoTimeout(5000);
                    Profile profile = new Profile(UUID.randomUUID(), mode, "localhost", socket.getLocalPort(),
                            "test", null, true, upgrade ? "STARTTLS" : "SSL_TLS",
                            mode+"@example.test", "Test", null);
                    profiles.save(profile, "random-test-value".toCharArray());
                    assertEquals(profile.id(), profiles.current().id());
                    assertFalse(profiles.current().encrypted().contains("random-test-value"));
                    var received = CompletableFuture.supplyAsync(() -> smtp(socket, mode, tls));
                    var delivery = CompletableFuture.supplyAsync(() -> {
                        try {
                            return post(url,mode,0,body,true);
                        } catch (Exception e) {
                            throw new CompletionException(e);
                        }
                    });
                    if (mode.equals("timeout")) {
                        receivedGreeting.get(3, TimeUnit.SECONDS);
                        assertEquals(409, post(url,mode,0,body,true).statusCode());
                    }
                    var response = delivery.get(6, TimeUnit.SECONDS);
                    String wire = received.get(6, TimeUnit.SECONDS);
                    boolean ok = upgrade || mode.equals("success");
                    assertEquals(ok ? 200 : 502, response.statusCode(), mode);
                    if (ok) {
                        assertEquals("{}", response.body());
                        assertTrue(wire.contains("multipart/alternative"));
                        assertTrue(wire.contains(mode + "@example.test"));
                        assertTrue(wire.contains("text/plain") && wire.contains("text/html"));
                    }
                    assertEquals(ok ? 200 : 409, post(url,mode,0,body,true).statusCode());
                }
            }
            db.update("INSERT INTO hook_receipt(event_id,state) SELECT 'bulk'||i,'sent' FROM generate_series(1,60) i");
            assertEquals(429, post(url,"limit",0,body,true).statusCode());
            assertEquals(1,db.queryForObject("select count(*) from smtp_profile where is_default",Integer.class));
        } finally {
            SSLContext.setDefault(original);
        }
    }

    private static SSLContext tls(Path temp) throws Exception {
        String pass = UUID.randomUUID().toString();
        Path path = temp.resolve("mock.p12");
        var tool = new ProcessBuilder("keytool","-genkeypair","-alias","mock","-keyalg","EC",
                "-groupname","secp256r1","-validity","2","-dname","CN=localhost","-ext",
                "SAN=dns:localhost,ip:127.0.0.1","-keystore",path.toString(),"-storetype","PKCS12",
                "-storepass:env","TEST_KEY_PASS");
        tool.environment().put("TEST_KEY_PASS", pass);
        assertEquals(0, tool.start().waitFor());
        var store = KeyStore.getInstance(path.toFile(),pass.toCharArray());
        var trust = TrustManagerFactory.getInstance(TrustManagerFactory.getDefaultAlgorithm());
        trust.init(store);
        var keys = KeyManagerFactory.getInstance(KeyManagerFactory.getDefaultAlgorithm());
        keys.init(store,pass.toCharArray());
        var tls = SSLContext.getInstance("TLS");
        tls.init(keys.getKeyManagers(),trust.getTrustManagers(),null);
        return tls;
    }

    private static final CompletableFuture<Void> receivedGreeting = new CompletableFuture<>();

    private static String smtp(ServerSocket server, String mode, SSLContext tls) {
        try (Socket socket = server.accept()) {
            socket.setSoTimeout(3000);
            PrintWriter out = new PrintWriter(socket.getOutputStream(), true, UTF_8);
            out.println("220 localhost ESMTP\r");
            if (mode.equals("timeout")) {
                receivedGreeting.complete(null);
                Thread.sleep(1350);
                return "";
            }
            BufferedReader in = new BufferedReader(new InputStreamReader(socket.getInputStream(), UTF_8));
            if (mode.equals("starttls")) {
                assertTrue(in.readLine().startsWith("EHLO"));
                out.println("250-localhost\r\n250 STARTTLS\r");
                assertEquals("STARTTLS", in.readLine());
                out.println("220 go\r");
                var secure = (SSLSocket) tls.getSocketFactory().createSocket(socket,"localhost",socket.getPort(),false);
                secure.setUseClientMode(false);
                in = new BufferedReader(new InputStreamReader(secure.getInputStream(), UTF_8));
                out = new PrintWriter(secure.getOutputStream(),true,UTF_8);
            }
            assertTrue(in.readLine().startsWith("EHLO"));
            out.println("250-localhost\r\n250 AUTH PLAIN\r");
            assertTrue(in.readLine().startsWith("AUTH PLAIN "));
            if (mode.equals("auth")) {
                out.println("535 denied\r");
                return "";
            }
            out.println("235 ok\r");
            assertTrue(in.readLine().startsWith("MAIL FROM:"));
            out.println("250 ok\r");
            assertTrue(in.readLine().startsWith("RCPT TO:"));
            out.println("250 ok\r");
            assertEquals("DATA", in.readLine());
            out.println("354 go\r");
            StringBuilder mime = new StringBuilder();
            String line;
            while (!(line = in.readLine()).equals(".")) mime.append(line).append('\n');
            if (!mode.equals("lost")) {
                out.println("250 accepted\r");
                in.readLine();
            }
            return mime.toString();
        } catch (Exception e) {
            throw new CompletionException(e);
        }
    }
}
