package com.example.fauna.chat.persistence;

import jakarta.persistence.AttributeConverter;
import jakarta.persistence.Converter;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.crypto.encrypt.Encryptors;
import org.springframework.security.crypto.encrypt.TextEncryptor;
import org.springframework.stereotype.Component;

@Component
@Converter(autoApply = false)
public class MessageContentConverter implements AttributeConverter<String, String> {

    private static final String ENCRYPTED_PREFIX = "enc:v1:";
    private static final String SALT = "7f4a8c2e91d6b305c8e1472a69f0bd53";

    private final TextEncryptor encryptor;

    public MessageContentConverter(@Value("${fauna.chat.message-encryption-key}") String encryptionKey) {
        if (encryptionKey == null || encryptionKey.isBlank()) {
            throw new IllegalStateException("Message encryption key must not be blank.");
        }
        this.encryptor = Encryptors.delux(encryptionKey, SALT);
    }

    @Override
    public String convertToDatabaseColumn(String content) {
        return content == null ? null : ENCRYPTED_PREFIX + encryptor.encrypt(content);
    }

    @Override
    public String convertToEntityAttribute(String storedContent) {
        if (storedContent == null || !storedContent.startsWith(ENCRYPTED_PREFIX)) {
            return storedContent;
        }
        return encryptor.decrypt(storedContent.substring(ENCRYPTED_PREFIX.length()));
    }
}
