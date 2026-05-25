package com.example.fauna.exception.authenticationAndVerificattion;

public class InvalidUserCredentials extends RuntimeException {
    public InvalidUserCredentials(String message) {
        super(message);
    }
}
