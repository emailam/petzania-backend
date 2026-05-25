package com.example.fauna.exception.user;

public class BlockingDoesNotExist extends RuntimeException {
    public BlockingDoesNotExist(String message){
        super(message);
    }
}
