package com.example.registrationmodule.exception.user;

public class FriendRequestAlreadyExists extends RuntimeException {
    public FriendRequestAlreadyExists(String message) {
        super(message);
    }
}
