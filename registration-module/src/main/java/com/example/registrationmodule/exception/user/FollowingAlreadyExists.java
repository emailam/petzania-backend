package com.example.registrationmodule.exception.user;

public class FollowingAlreadyExists extends RuntimeException {
    public FollowingAlreadyExists(String message) {
        super(message);
    }
}
