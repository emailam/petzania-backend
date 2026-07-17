package com.example.fauna._chat.model.exception;

// 404 not found
public class UserChatNotFound extends RuntimeException {
    public UserChatNotFound(String message) {
        super(message);
    }
}
