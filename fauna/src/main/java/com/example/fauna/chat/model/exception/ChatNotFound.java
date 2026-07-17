package com.example.fauna._chat.model.exception;

// 404 not found
public class ChatNotFound extends RuntimeException {
    public ChatNotFound(String message) {
        super(message);
    }
}
