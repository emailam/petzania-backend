package com.example.fauna.activity.model.exception;

public class ActivityNotAllowed extends RuntimeException {
    public ActivityNotAllowed(String message) {
        super(message);
    }
}
