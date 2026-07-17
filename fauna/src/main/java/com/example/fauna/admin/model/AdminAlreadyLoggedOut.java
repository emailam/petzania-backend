package com.example.fauna.admin;

public class AdminAlreadyLoggedOut extends RuntimeException {
    public AdminAlreadyLoggedOut(String message) {
        super(message);
    }
}

