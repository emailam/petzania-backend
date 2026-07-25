package com.example.fauna.pet.model.exception;

public class PetLimitExceeded extends RuntimeException {
    public PetLimitExceeded(String message) {
        super(message);
    }
}
