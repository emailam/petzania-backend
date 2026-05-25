package com.example.fauna.exception.user;

public class UserAlreadyLoggedOut extends RuntimeException {
    public UserAlreadyLoggedOut(String message) {
        super(message);
    }
}
