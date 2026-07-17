package com.example.fauna.user.exception;

public class UserAlreadySystematicallyBlocked extends RuntimeException {
    public UserAlreadySystematicallyBlocked(String message) {
        super(message);
    }
}
