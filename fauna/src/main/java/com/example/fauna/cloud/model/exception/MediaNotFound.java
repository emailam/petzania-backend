package com.example.fauna._cloud.model.exception;

// 404 not found
public class MediaNotFound extends RuntimeException {
    public MediaNotFound(String message) {
        super(message);
    }
}

