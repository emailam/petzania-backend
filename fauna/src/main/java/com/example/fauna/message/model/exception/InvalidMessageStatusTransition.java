package com.example.fauna.message.model;

// 400 Bad Request
public class InvalidMessageStatusTransition extends RuntimeException {
    public InvalidMessageStatusTransition(String message) {
        super(message);
    }
}
