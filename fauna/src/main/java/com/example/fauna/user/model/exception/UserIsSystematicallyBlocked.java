package com.example.fauna.user.model.exception;

public class UserIsSystematicallyBlocked extends RuntimeException {
    public UserIsSystematicallyBlocked(String message) {
        super(message);
    }
}
