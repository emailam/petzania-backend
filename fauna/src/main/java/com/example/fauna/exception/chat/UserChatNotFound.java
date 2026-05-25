package com.example.fauna.exception.chat;

// 404 not found
public class UserChatNotFound extends RuntimeException {
    public UserChatNotFound(String message) {
        super(message);
    }
}
