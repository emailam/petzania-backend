package com.example.fauna.user.model.exception;

public class UserAlreadySystematicallyUnblocked extends RuntimeException {
    public UserAlreadySystematicallyUnblocked(String message) {
        super(message);
    }
}
