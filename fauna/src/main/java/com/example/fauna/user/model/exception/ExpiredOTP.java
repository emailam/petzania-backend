package com.example.fauna.user.model.exception;

// 400 bad request
public class ExpiredOTP extends RuntimeException {
    public ExpiredOTP(String message){
        super(message);
    }
}
