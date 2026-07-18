package com.example.fauna.user.model.exception;

// 409 conflict
public class EmailAlreadyExists extends RuntimeException {
    public EmailAlreadyExists(String message) {
        super(message);
    }
}
