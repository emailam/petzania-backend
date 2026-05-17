package com.example.registrationmodule.exception.user;

public class FriendshipDoesNotExist extends RuntimeException{
    public FriendshipDoesNotExist(String message){
        super(message);
    }
}
