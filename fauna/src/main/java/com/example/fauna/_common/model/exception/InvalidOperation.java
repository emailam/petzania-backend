package com.example.fauna._common.model;

// 403 forbidden
public class InvalidOperation extends RuntimeException {
    public InvalidOperation(String message) {
        super(message);
    }
}
