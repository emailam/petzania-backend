package com.example.fauna.chat.persistence;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class MessageContentConverterTest {

    private static final String TEST_KEY = "test-only-message-encryption-key";

    private final MessageContentConverter converter = new MessageContentConverter(TEST_KEY);

    @Test
    void encryptsForDatabaseAndDecryptsForApplication() {
        String plaintext = "Hello dog!";

        String storedValue = converter.convertToDatabaseColumn(plaintext);

        assertTrue(storedValue.startsWith("enc:v1:"));
        assertNotEquals(plaintext, storedValue);
        assertEquals(plaintext, converter.convertToEntityAttribute(storedValue));
    }

    @Test
    void identicalMessagesProduceDifferentCiphertext() {
        assertNotEquals(
                converter.convertToDatabaseColumn("same message"),
                converter.convertToDatabaseColumn("same message")
        );
    }

    @Test
    void rejectsModifiedCiphertext() {
        String storedValue = converter.convertToDatabaseColumn("private message");
        String modifiedValue = storedValue.substring(0, storedValue.length() - 1)
                + (storedValue.endsWith("0") ? "1" : "0");

        assertThrows(RuntimeException.class, () -> converter.convertToEntityAttribute(modifiedValue));
    }

    @Test
    void keepsNullAndLegacyPlaintextReadable() {
        assertNull(converter.convertToDatabaseColumn(null));
        assertNull(converter.convertToEntityAttribute(null));
        assertEquals("old plaintext", converter.convertToEntityAttribute("old plaintext"));
    }

    @Test
    void rejectsBlankKey() {
        assertThrows(IllegalStateException.class, () -> new MessageContentConverter(" "));
    }
}
