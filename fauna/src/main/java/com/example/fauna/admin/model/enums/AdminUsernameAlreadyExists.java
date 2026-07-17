package com.example.fauna.admin.model;

public class AdminUsernameAlreadyExists extends RuntimeException {
    public AdminUsernameAlreadyExists(String message) {
        super(message);
    }
}