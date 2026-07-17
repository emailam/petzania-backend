package com.example.fauna.user.exception;

public class UserAlreadySystematicallyUnblocked extends RuntimeException {
    public UserAlreadySystematicallyUnblocked(String message) {
        super(message);
    }
}
