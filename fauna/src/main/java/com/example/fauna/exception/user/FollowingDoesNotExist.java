package com.example.fauna.exception.user;

public class FollowingDoesNotExist extends RuntimeException{
    public FollowingDoesNotExist(String message){
        super(message);
    }
}
