package com.example.fauna.user;

public class FollowingAlreadyExists extends RuntimeException {
    public FollowingAlreadyExists(String message) {
        super(message);
    }
}
