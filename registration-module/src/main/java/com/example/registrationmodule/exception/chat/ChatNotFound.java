package com.example.registrationmodule.exception.chat;

// 404 not found
public class ChatNotFound extends RuntimeException {
    public ChatNotFound(String message) {
        super(message);
    }
}
