package com.example.fauna.pet.model;

// 404 not found
public class PetNotFound extends RuntimeException {
    public PetNotFound(String message) {
        super(message);
    }
}
