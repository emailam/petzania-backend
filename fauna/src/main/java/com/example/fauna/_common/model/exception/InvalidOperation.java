package com.example.fauna._common.model.exception;

// 403 forbidden
public class InvalidOperation extends RuntimeException {
    public InvalidOperation(String message) {
        super(message);
    }
}
