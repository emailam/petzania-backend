package com.example.fauna._common.model.exception;

// 403 forbidden

public class UserAccessDenied extends RuntimeException {
    public UserAccessDenied(String message) {
        super(message);
    }
}
