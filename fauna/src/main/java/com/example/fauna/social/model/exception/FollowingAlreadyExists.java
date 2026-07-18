package com.example.fauna.social.model.exception;

public class FollowingAlreadyExists extends RuntimeException {
    public FollowingAlreadyExists(String message) {
        super(message);
    }
}
