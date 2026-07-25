package com.example.fauna._common.model.exception;

public class InvalidToken extends RuntimeException {
    public InvalidToken(String message){
        super(message);
    }
}
