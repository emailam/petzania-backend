package com.example.fauna.exception.user;

public class FriendRequestNotFound extends RuntimeException{
    public FriendRequestNotFound(String message){
        super(message);
    }
}
