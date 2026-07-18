package com.example.fauna.partner.model.exception;

// 400 bad request
public class SwipeNotAllowed extends RuntimeException {
    public SwipeNotAllowed(String message) {
        super(message);
    }
}
