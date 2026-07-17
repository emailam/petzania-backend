package com.example.fauna._cloud.model.exception;

// 400 bad request
public class InvalidMediaFile extends RuntimeException {
    public InvalidMediaFile(String message) {
        super(message);
    }
}

