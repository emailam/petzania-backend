package com.example.fauna.message.model;

// 404 not found
public class MessageNotFound extends RuntimeException {
    public MessageNotFound(String message) {
        super(message);
    }
}
