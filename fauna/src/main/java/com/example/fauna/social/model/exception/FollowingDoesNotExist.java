package com.example.fauna.social.model.exception;

public class FollowingDoesNotExist extends RuntimeException{
    public FollowingDoesNotExist(String message){
        super(message);
    }
}
