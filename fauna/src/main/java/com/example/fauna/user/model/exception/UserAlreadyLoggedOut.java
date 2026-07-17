package com.example.fauna.user.exception;

public class UserAlreadyLoggedOut extends RuntimeException {
    public UserAlreadyLoggedOut(String message) {
        super(message);
    }
}
