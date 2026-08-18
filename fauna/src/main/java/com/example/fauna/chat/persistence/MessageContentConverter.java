package com.example.fauna.chat.persistence;

import com.example.fauna.chat.crypto.MessageContentCipher;
import jakarta.persistence.AttributeConverter;
import jakarta.persistence.Converter;
import org.springframework.stereotype.Component;

@Component
@Converter(autoApply = false)
public class MessageContentConverter implements AttributeConverter<String, String> {

    private final MessageContentCipher messageContentCipher;

    public MessageContentConverter(MessageContentCipher messageContentCipher) {
        this.messageContentCipher = messageContentCipher;
    }

    @Override
    public String convertToDatabaseColumn(String attribute) {
        return messageContentCipher.encrypt(attribute);
    }

    @Override
    public String convertToEntityAttribute(String databaseValue) {
        return messageContentCipher.decrypt(databaseValue);
    }
}
