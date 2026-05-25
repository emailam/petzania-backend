package com.example.fauna.exception.pet;

// 404 not found
public class PetNotFound extends RuntimeException {
    public PetNotFound(String message) {
        super(message);
    }
}
