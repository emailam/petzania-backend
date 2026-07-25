package com.example.fauna.chat.model.exception;

// 400 Bad Request
public class InvalidMessageStatusTransition extends RuntimeException {
    public InvalidMessageStatusTransition(String message) {
        super(message);
    }
}
