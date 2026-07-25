package com.example.fauna.partner.model.exception;

public class PetAlreadyMatched extends RuntimeException {
    public PetAlreadyMatched(String message) {
        super(message);
    }
}
