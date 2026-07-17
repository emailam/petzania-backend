package com.example.fauna.admin;

public class AdminUsernameAlreadyExists extends RuntimeException {
    public AdminUsernameAlreadyExists(String message) {
        super(message);
    }
}