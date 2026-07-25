package com.example.fauna.admin.model.exception;

public class AdminUsernameAlreadyExists extends RuntimeException {
    public AdminUsernameAlreadyExists(String message) {
        super(message);
    }
}