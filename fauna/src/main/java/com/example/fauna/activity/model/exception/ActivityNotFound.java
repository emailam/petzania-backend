package com.example.fauna.activity.model.exception;

public class ActivityNotFound extends RuntimeException {
    public ActivityNotFound(String message) {
        super(message);
    }
}
