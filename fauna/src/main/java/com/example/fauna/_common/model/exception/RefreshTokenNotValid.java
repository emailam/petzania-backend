package com.example.fauna._common.model;

public class RefreshTokenNotValid extends RuntimeException {
    public RefreshTokenNotValid(String message) {
        super(message);
    }
}
