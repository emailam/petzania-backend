package com.example.fauna.chat.crypto;

import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;
import java.util.Base64;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class MessageContentCipherTest {

    private static final String ENVELOPE_PREFIX = "enc:v1:";
    private static final int NONCE_LENGTH_BYTES = 12;
    private static final int AUTHENTICATION_TAG_LENGTH_BYTES = 16;
    private static final String KEY = encodedKey("0123456789abcdef0123456789abcdef");
    private static final String DIFFERENT_KEY = encodedKey("abcdef0123456789abcdef0123456789");

    private final MessageContentCipher cipher = new MessageContentCipher(KEY);

    @Test
    void nullValuesRoundTripAsNull() {
        assertNull(cipher.encrypt(null));
        assertNull(cipher.decrypt(null));
    }

    @Test
    void encryptAndDecryptPreservesUnicodeAndEmoji() {
        String plaintext = "مرحبا يا صديقي 🐶🐾 — hello";

        String storedValue = cipher.encrypt(plaintext);

        assertNotEquals(plaintext, storedValue);
        assertEquals(plaintext, cipher.decrypt(storedValue));
    }

    @Test
    void encryptAndDecryptPreservesMaximumLengthMessage() {
        String plaintext = "x".repeat(1_000);

        assertEquals(plaintext, cipher.decrypt(cipher.encrypt(plaintext)));
    }

    @Test
    void encryptUsesFreshNonceForEveryWrite() {
        String plaintext = "same message";

        String first = cipher.encrypt(plaintext);
        String second = cipher.encrypt(plaintext);

        assertNotEquals(first, second);
        assertEquals(plaintext, cipher.decrypt(first));
        assertEquals(plaintext, cipher.decrypt(second));
    }

    @Test
    void encryptedValueUsesVersionedNonceCiphertextAndTagEnvelope() {
        String plaintext = "message";

        String storedValue = cipher.encrypt(plaintext);

        assertTrue(storedValue.startsWith(ENVELOPE_PREFIX));
        byte[] payload = Base64.getDecoder().decode(storedValue.substring(ENVELOPE_PREFIX.length()));
        assertEquals(
                NONCE_LENGTH_BYTES + plaintext.getBytes(StandardCharsets.UTF_8).length + AUTHENTICATION_TAG_LENGTH_BYTES,
                payload.length
        );
    }

    @Test
    void decryptReturnsLegacyPlaintextUnchanged() {
        String legacyPlaintext = "message saved before encryption";

        assertEquals(legacyPlaintext, cipher.decrypt(legacyPlaintext));
        assertEquals("enc: ordinary legacy text", cipher.decrypt("enc: ordinary legacy text"));
    }

    @Test
    void decryptRejectsUnsupportedEncryptedVersion() {
        IllegalStateException exception = assertThrows(
                IllegalStateException.class,
                () -> cipher.decrypt("enc:v2:YWJj")
        );

        assertGenericFailure(exception, "enc:v2:YWJj");
    }

    @Test
    void decryptRejectsMalformedBase64Payload() {
        String malformed = ENVELOPE_PREFIX + "not-valid-base64!";

        IllegalStateException exception = assertThrows(
                IllegalStateException.class,
                () -> cipher.decrypt(malformed)
        );

        assertGenericFailure(exception, malformed);
    }

    @Test
    void decryptRejectsPayloadTooShortToContainNonceAndTag() {
        String malformed = ENVELOPE_PREFIX + Base64.getEncoder().encodeToString(new byte[12]);

        IllegalStateException exception = assertThrows(
                IllegalStateException.class,
                () -> cipher.decrypt(malformed)
        );

        assertGenericFailure(exception, malformed);
    }

    @Test
    void decryptRejectsTamperedCiphertext() {
        String plaintext = "do not alter me";
        String storedValue = cipher.encrypt(plaintext);
        byte[] payload = Base64.getDecoder().decode(storedValue.substring(ENVELOPE_PREFIX.length()));
        payload[payload.length - 1] ^= 1;
        String tampered = ENVELOPE_PREFIX + Base64.getEncoder().encodeToString(payload);

        IllegalStateException exception = assertThrows(
                IllegalStateException.class,
                () -> cipher.decrypt(tampered)
        );

        assertGenericFailure(exception, plaintext, tampered, KEY);
    }

    @Test
    void decryptRejectsCiphertextEncryptedWithDifferentKey() {
        String plaintext = "private message";
        String storedValue = cipher.encrypt(plaintext);
        MessageContentCipher otherCipher = new MessageContentCipher(DIFFERENT_KEY);

        IllegalStateException exception = assertThrows(
                IllegalStateException.class,
                () -> otherCipher.decrypt(storedValue)
        );

        assertGenericFailure(exception, plaintext, storedValue, KEY, DIFFERENT_KEY);
    }

    @Test
    void constructorRejectsMissingOrInvalidKeys() {
        assertThrows(IllegalStateException.class, () -> new MessageContentCipher(null));
        assertThrows(IllegalStateException.class, () -> new MessageContentCipher(""));
        assertThrows(IllegalStateException.class, () -> new MessageContentCipher("not-base64!"));
        assertThrows(IllegalStateException.class, () -> new MessageContentCipher(encodedKey("too-short")));
        assertThrows(IllegalStateException.class, () -> new MessageContentCipher(encodedKey("x".repeat(33))));
    }

    private static String encodedKey(String rawKey) {
        return Base64.getEncoder().encodeToString(rawKey.getBytes(StandardCharsets.UTF_8));
    }

    private static void assertGenericFailure(IllegalStateException exception, String... secrets) {
        String message = exception.getMessage();
        for (String secret : secrets) {
            if (message != null) {
                assertFalse(message.contains(secret));
            }
        }
    }
}
