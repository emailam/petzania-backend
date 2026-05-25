package com.example.fauna.exception.authenticationAndVerificattion;

// 400 bad request
public class ExpiredOTP extends RuntimeException {
    public ExpiredOTP(String message){
        super(message);
    }
}
