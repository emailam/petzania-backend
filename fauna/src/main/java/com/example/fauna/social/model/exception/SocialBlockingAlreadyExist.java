package com.example.fauna.social.model.exception;

public class SocialBlockingAlreadyExist extends RuntimeException {
    public SocialBlockingAlreadyExist(String message) {
        super(message);
    }
}
