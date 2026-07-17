package com.example.fauna._common.model;

public class InvalidToken extends RuntimeException {
    public InvalidToken(String message){
        super(message);
    }
}
