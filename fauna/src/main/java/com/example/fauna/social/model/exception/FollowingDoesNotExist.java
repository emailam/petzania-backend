package com.example.fauna.user;

public class FollowingDoesNotExist extends RuntimeException{
    public FollowingDoesNotExist(String message){
        super(message);
    }
}
