package com.example.fauna.user.model.exception;

public class UserAlreadySystematicallyBlocked extends RuntimeException {
    public UserAlreadySystematicallyBlocked(String message) {
        super(message);
    }
}
