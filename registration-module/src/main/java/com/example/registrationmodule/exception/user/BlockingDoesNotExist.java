package com.example.registrationmodule.exception.user;

public class BlockingDoesNotExist extends RuntimeException {
    public BlockingDoesNotExist(String message){
        super(message);
    }
}
