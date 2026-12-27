package com.akmadnudin.gateway;

import jakarta.mail.*;
import jakarta.mail.internet.*;
import java.net.*;
import java.util.*;
import javax.net.SocketFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import static java.nio.charset.StandardCharsets.UTF_8;

@Component
class Relay {
    private final CipherBox box;
    private final Properties defaults = new Properties();

    Relay(CipherBox box, @Value("${SMTP_CONNECT_TIMEOUT:5000}") int connect,
          @Value("${SMTP_READ_TIMEOUT:10000}") int read,
          @Value("${SMTP_WRITE_TIMEOUT:10000}") int write) {
        this.box = box;
        Guard.require(connect > 0 && read > 0 && write > 0);
        defaults.setProperty("mail.smtp.connectiontimeout", Integer.toString(connect));
        defaults.setProperty("mail.smtp.timeout", Integer.toString(read));
        defaults.setProperty("mail.smtp.writetimeout", Integer.toString(write));
        defaults.setProperty("mail.smtp.socketFactory.fallback", "false");
        defaults.setProperty("mail.smtp.ssl.checkserveridentity", "true");
        defaults.setProperty("mail.smtp.ssl.protocols", "TLSv1.3 TLSv1.2");
        defaults.setProperty("mail.smtp.quitwait", "false");
        defaults.setProperty("mail.smtp.localhost", "delivery.invalid");
        defaults.setProperty("mail.smtp.auth.mechanisms", "PLAIN LOGIN");
    }

    SocketFactory sockets(Profile profile) throws UnknownHostException {
        InetAddress[] addresses = InetAddress.getAllByName(profile.host());
        for (var address : addresses) PublicSockets.requirePublic(address);
        return new PublicSockets(addresses[0], profile.port());
    }

    void send(Profile p, List<Letter> letters) throws Exception {
        var props = new Properties();
        props.putAll(defaults);
        props.put("mail.smtp.socketFactory", sockets(p));
        props.setProperty("mail.smtp.auth", Boolean.toString(p.auth()));
        if (p.encryption().equals("SSL_TLS")) {
            props.setProperty("mail.smtp.ssl.enable", "true");
        } else {
            props.setProperty("mail.smtp.starttls.enable", "true");
            props.setProperty("mail.smtp.starttls.required", "true");
        }
        String user = p.username();
        if (p.auth() && user.startsWith("oauth2:")) {
            user = Guard.required(user.substring(7), 247);
            props.setProperty("mail.smtp.auth.mechanisms", "XOAUTH2");
        }
        Session session = Session.getInstance(props);
        try (Transport transport = session.getTransport("smtp")) {
            byte[] secret = p.auth() ? box.open(p.context(), Base64.getDecoder().decode(p.encrypted())) : null;
            try {
                transport.connect(p.host(), p.port(), user, secret == null ? null : new String(secret, UTF_8));
            } finally {
                if (secret != null) Arrays.fill(secret, (byte) 0);
            }
            for (Letter letter : letters) {
                MimeMessage msg = new MimeMessage(session);
                msg.setFrom(new InternetAddress(p.sender(), p.display(), "UTF-8"));
                if (p.reply() != null) msg.setReplyTo(new Address[]{new InternetAddress(p.reply())});
                msg.setRecipient(Message.RecipientType.TO, new InternetAddress(letter.to()));
                msg.setSubject(letter.subject(), "UTF-8");
                var body = new MimeMultipart("alternative");
                var plain = new MimeBodyPart();
                plain.setText(letter.text(), "UTF-8");
                body.addBodyPart(plain);
                var html = new MimeBodyPart();
                html.setText(letter.html(), "UTF-8", "html");
                body.addBodyPart(html);
                msg.setContent(body);
                msg.saveChanges();
                transport.sendMessage(msg, msg.getAllRecipients());
            }
        }
    }
}
