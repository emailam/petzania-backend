package com.example.fauna.social.model.exception;

public class BlockingAlreadyExist extends RuntimeException {
    public BlockingAlreadyExist(String message) {
        super(message);
    }
}
