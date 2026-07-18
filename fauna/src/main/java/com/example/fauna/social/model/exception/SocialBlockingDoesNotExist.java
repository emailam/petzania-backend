package com.example.fauna.social.model.exception;

public class SocialBlockingDoesNotExist extends RuntimeException {
    public SocialBlockingDoesNotExist(String message){
        super(message);
    }
}
