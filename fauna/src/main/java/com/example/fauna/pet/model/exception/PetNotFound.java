package com.example.fauna.pet.model.exception;

// 404 not found
public class PetNotFound extends RuntimeException {
    public PetNotFound(String message) {
        super(message);
    }
}
