package com.example.fauna.exception.user;

public class BlockingAlreadyExist extends RuntimeException {
    public BlockingAlreadyExist(String message) {
        super(message);
    }
}
