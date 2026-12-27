package com.akmadnudin.gateway;

import static java.nio.charset.StandardCharsets.UTF_8;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.security.*;
import java.util.*;

import javax.crypto.*;
import javax.crypto.spec.*;

@Component
final class CipherBox {
    private final SecretKeySpec key;
    private final SecureRandom random = new SecureRandom();

    CipherBox(@Value("${SMTP_ENCRYPTION_KEY}") String master) {
        byte[] bytes = Base64.getDecoder().decode(master);
        if (bytes.length != 32) throw new IllegalArgumentException("Expected 256-bit master key");
        key = new SecretKeySpec(bytes, "AES");
        Arrays.fill(bytes, (byte) 0);
    }

    byte[] seal(String context, byte[] input) {
        byte[] iv = new byte[12];
        random.nextBytes(iv);
        byte[] ciphertext = process(Cipher.ENCRYPT_MODE, context, iv, input);
        byte[] out = Arrays.copyOf(iv, iv.length + ciphertext.length);
        System.arraycopy(ciphertext, 0, out, iv.length, ciphertext.length);
        return out;
    }

    byte[] open(String context, byte[] data) {
        if (data.length < 28) throw new IllegalArgumentException("Invalid envelope");
        return process(
                Cipher.DECRYPT_MODE,
                context,
                Arrays.copyOf(data, 12),
                Arrays.copyOfRange(data, 12, data.length));
    }

    private byte[] process(int mode, String purpose, byte[] nonce, byte[] data) {
        try {
            Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
            cipher.init(mode, key, new GCMParameterSpec(128, nonce));
            cipher.updateAAD(purpose.getBytes(UTF_8));
            return cipher.doFinal(data);
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException("Invalid encrypted record");
        }
    }

}
