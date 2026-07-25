package com.example.fauna.user.model.exception;

// 409 conflict

public class UserUsernameAlreadyExists extends RuntimeException {
    public UserUsernameAlreadyExists(String message) {
        super(message);
    }
}
