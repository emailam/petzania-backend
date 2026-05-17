package com.example.registrationmodule.exception.chat;

// 404 not found
public class UserChatNotFound extends RuntimeException {
    public UserChatNotFound(String message) {
        super(message);
    }
}
