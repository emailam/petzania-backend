package com.example.fauna.exception.user;

public class FollowingAlreadyExists extends RuntimeException {
    public FollowingAlreadyExists(String message) {
        super(message);
    }
}
