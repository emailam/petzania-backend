package com.example.fauna.exception.authenticationAndVerificattion;

public class RefreshTokenNotValid extends RuntimeException {
    public RefreshTokenNotValid(String message) {
        super(message);
    }
}
