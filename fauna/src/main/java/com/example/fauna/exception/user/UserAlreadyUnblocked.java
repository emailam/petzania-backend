package com.example.fauna.exception.user;

public class UserAlreadyUnblocked extends RuntimeException {
    public UserAlreadyUnblocked(String message) {
        super(message);
    }
}
