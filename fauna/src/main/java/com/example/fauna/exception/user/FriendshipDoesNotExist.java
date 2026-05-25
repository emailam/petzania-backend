package com.example.fauna.exception.user;

public class FriendshipDoesNotExist extends RuntimeException{
    public FriendshipDoesNotExist(String message){
        super(message);
    }
}
