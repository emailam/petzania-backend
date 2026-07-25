package com.example.fauna.user.model.exception;

public class UserAlreadyLoggedOut extends RuntimeException {
    public UserAlreadyLoggedOut(String message) {
        super(message);
    }
}
