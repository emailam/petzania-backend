package com.example.fauna._common.model;

// 403 forbidden

public class UserAccessDenied extends RuntimeException {
    public UserAccessDenied(String message) {
        super(message);
    }
}
