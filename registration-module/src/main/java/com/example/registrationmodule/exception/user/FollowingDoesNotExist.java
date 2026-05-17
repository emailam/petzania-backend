package com.example.registrationmodule.exception.user;

public class FollowingDoesNotExist extends RuntimeException{
    public FollowingDoesNotExist(String message){
        super(message);
    }
}
