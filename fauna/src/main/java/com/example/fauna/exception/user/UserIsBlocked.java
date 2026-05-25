package com.example.fauna.exception.user;

public class UserIsBlocked extends RuntimeException {
    public UserIsBlocked(String message) {
        super(message);
    }
}
