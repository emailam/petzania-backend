package com.example.fauna._app.model.exception;

public class AppConfigNotFound extends RuntimeException {
    public AppConfigNotFound(String message) {
        super(message);
    }
}
