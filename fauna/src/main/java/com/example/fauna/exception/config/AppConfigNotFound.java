package com.example.fauna.exception.config;

public class AppConfigNotFound extends RuntimeException {
    public AppConfigNotFound(String message) {
        super(message);
    }
}
