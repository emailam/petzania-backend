package com.example.fauna.admin.model;

// 404 not found
public class AdminNotFound extends RuntimeException {
    public AdminNotFound(String message) {
        super(message);
    }
}