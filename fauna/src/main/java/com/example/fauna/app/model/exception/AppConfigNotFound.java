package com.example.fauna.app.model.exception;

public class AppConfigNotFound extends RuntimeException {
    public AppConfigNotFound(String message) {
        super(message);
    }
}
