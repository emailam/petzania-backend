package com.example.fauna.chat.model.exception;

// 404 not found
public class MessageNotFound extends RuntimeException {
    public MessageNotFound(String message) {
        super(message);
    }
}
