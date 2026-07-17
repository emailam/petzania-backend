package com.example.fauna.user;

public class BlockingDoesNotExist extends RuntimeException {
    public BlockingDoesNotExist(String message){
        super(message);
    }
}
