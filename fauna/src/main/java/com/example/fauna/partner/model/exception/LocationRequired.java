package com.example.fauna.partner.model.exception;

public class LocationRequired extends RuntimeException {
    public LocationRequired(String message) {
        super(message);
    }
}
