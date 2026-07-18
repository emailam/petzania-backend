package com.example.fauna.chat.model.exception;

// 409 Conflict
public class MessageNotUpdatable extends RuntimeException {
    public MessageNotUpdatable(String message) {
        super(message);
    }
}
