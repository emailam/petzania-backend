package com.example.fauna.chat.crypto;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import javax.crypto.Cipher;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.SecureRandom;
import java.util.Arrays;
import java.util.Base64;
import java.util.regex.Pattern;

@Component
public class MessageContentCipher {

    private static final String VERSIONED_PREFIX = "enc:v1:";
    private static final Pattern VERSIONED_ENVELOPE = Pattern.compile("^enc:v\\d+:");
    private static final String TRANSFORMATION = "AES/GCM/NoPadding";
    private static final int KEY_LENGTH_BYTES = 32;
    private static final int NONCE_LENGTH_BYTES = 12;
    private static final int AUTHENTICATION_TAG_LENGTH_BITS = 128;
    private static final int AUTHENTICATION_TAG_LENGTH_BYTES = AUTHENTICATION_TAG_LENGTH_BITS / Byte.SIZE;

    private final SecretKeySpec key;
    private final SecureRandom secureRandom = new SecureRandom();

    public MessageContentCipher(@Value("${fauna.chat.message-encryption-key}") String encodedKey) {
        byte[] decodedKey;
        try {
            decodedKey = Base64.getDecoder().decode(encodedKey);
        } catch (IllegalArgumentException | NullPointerException exception) {
            throw new IllegalStateException(
                    "Message encryption key must be a Base64-encoded 32-byte key."
            );
        }

        if (decodedKey.length != KEY_LENGTH_BYTES) {
            throw new IllegalStateException(
                    "Message encryption key must be a Base64-encoded 32-byte key."
            );
        }

        this.key = new SecretKeySpec(decodedKey, "AES");
        Arrays.fill(decodedKey, (byte) 0);
    }

    public String encrypt(String plaintext) {
        if (plaintext == null) {
            return null;
        }

        try {
            byte[] nonce = new byte[NONCE_LENGTH_BYTES];
            secureRandom.nextBytes(nonce);

            Cipher cipher = Cipher.getInstance(TRANSFORMATION);
            cipher.init(
                    Cipher.ENCRYPT_MODE,
                    key,
                    new GCMParameterSpec(AUTHENTICATION_TAG_LENGTH_BITS, nonce)
            );
            byte[] encryptedContent = cipher.doFinal(plaintext.getBytes(StandardCharsets.UTF_8));
            byte[] payload = new byte[nonce.length + encryptedContent.length];
            System.arraycopy(nonce, 0, payload, 0, nonce.length);
            System.arraycopy(encryptedContent, 0, payload, nonce.length, encryptedContent.length);

            return VERSIONED_PREFIX + Base64.getEncoder().encodeToString(payload);
        } catch (GeneralSecurityException exception) {
            throw new IllegalStateException("Could not encrypt message content.", exception);
        }
    }

    public String decrypt(String storedValue) {
        if (storedValue == null) {
            return storedValue;
        }
        if (!storedValue.startsWith(VERSIONED_PREFIX)) {
            if (VERSIONED_ENVELOPE.matcher(storedValue).find()) {
                throw new IllegalStateException("Unsupported encrypted message format.");
            }
            return storedValue;
        }

        try {
            byte[] payload = Base64.getDecoder().decode(storedValue.substring(VERSIONED_PREFIX.length()));
            if (payload.length < NONCE_LENGTH_BYTES + AUTHENTICATION_TAG_LENGTH_BYTES) {
                throw new IllegalStateException("Could not decrypt message content.");
            }

            byte[] nonce = Arrays.copyOfRange(payload, 0, NONCE_LENGTH_BYTES);
            byte[] encryptedContent = Arrays.copyOfRange(payload, NONCE_LENGTH_BYTES, payload.length);

            Cipher cipher = Cipher.getInstance(TRANSFORMATION);
            cipher.init(
                    Cipher.DECRYPT_MODE,
                    key,
                    new GCMParameterSpec(AUTHENTICATION_TAG_LENGTH_BITS, nonce)
            );
            byte[] plaintext = cipher.doFinal(encryptedContent);
            return new String(plaintext, StandardCharsets.UTF_8);
        } catch (IllegalArgumentException | GeneralSecurityException exception) {
            throw new IllegalStateException("Could not decrypt message content.", exception);
        }
    }
}
