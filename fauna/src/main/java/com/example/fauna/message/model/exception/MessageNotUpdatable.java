package com.example.fauna.message.model;

// 409 Conflict
public class MessageNotUpdatable extends RuntimeException {
    public MessageNotUpdatable(String message) {
        super(message);
    }
}
