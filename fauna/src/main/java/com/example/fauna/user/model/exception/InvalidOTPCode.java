package com.example.fauna.user.exception;

// 400 bad request
public class InvalidOTPCode extends RuntimeException {
    public InvalidOTPCode(String message) {
        super(message);
    }
}
