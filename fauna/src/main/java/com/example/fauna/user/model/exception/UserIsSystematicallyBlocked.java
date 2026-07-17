package com.example.fauna.user.exception;

public class UserIsSystematicallyBlocked extends RuntimeException {
    public UserIsSystematicallyBlocked(String message) {
        super(message);
    }
}
