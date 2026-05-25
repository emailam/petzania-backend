package com.example.fauna.exception.user;

public class FriendshipAlreadyExist extends RuntimeException {
    public FriendshipAlreadyExist(String message) {
        super(message);
    }
}
