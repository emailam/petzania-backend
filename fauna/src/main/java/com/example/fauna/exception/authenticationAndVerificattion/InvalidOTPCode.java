package com.example.fauna.exception.authenticationAndVerificattion;

// 400 bad request
public class InvalidOTPCode extends RuntimeException {
    public InvalidOTPCode(String message) {
        super(message);
    }
}
