package com.example.fauna.exception.user;

// 404 not found

public class AuthenticatedUserNotFound extends RuntimeException {
    public AuthenticatedUserNotFound(String message) {
        super(message);
    }
}
