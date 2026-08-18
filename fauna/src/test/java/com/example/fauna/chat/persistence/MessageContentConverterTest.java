package com.example.fauna.chat.persistence;

import com.example.fauna.chat.crypto.MessageContentCipher;
import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;
import java.util.Base64;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class MessageContentConverterTest {

    private static final String KEY = Base64.getEncoder().encodeToString(
            "0123456789abcdef0123456789abcdef".getBytes(StandardCharsets.UTF_8)
    );

    private final MessageContentConverter converter = new MessageContentConverter(new MessageContentCipher(KEY));

    @Test
    void converterKeepsNullValuesNull() {
        assertNull(converter.convertToDatabaseColumn(null));
        assertNull(converter.convertToEntityAttribute(null));
    }

    @Test
    void converterEncryptsForDatabaseAndDecryptsForEntity() {
        String plaintext = "مرحبا from the converter 🐕";

        String storedValue = converter.convertToDatabaseColumn(plaintext);

        assertNotEquals(plaintext, storedValue);
        assertTrue(storedValue.startsWith("enc:v1:"));
        assertEquals(plaintext, converter.convertToEntityAttribute(storedValue));
    }

    @Test
    void converterLeavesLegacyDatabaseValuesReadable() {
        String legacyPlaintext = "old unencrypted message";

        assertEquals(legacyPlaintext, converter.convertToEntityAttribute(legacyPlaintext));
    }
}
