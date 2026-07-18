package com.example.fauna.social.model.exception;

// 403
public class SocialBlockingExist extends RuntimeException {
    public SocialBlockingExist(String message) {
        super(message);
    }
}
