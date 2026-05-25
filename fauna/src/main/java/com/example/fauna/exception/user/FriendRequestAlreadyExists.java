package com.example.fauna.exception.user;

public class FriendRequestAlreadyExists extends RuntimeException {
    public FriendRequestAlreadyExists(String message) {
        super(message);
    }
}
