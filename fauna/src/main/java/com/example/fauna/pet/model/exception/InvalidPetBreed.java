package com.example.fauna.pet.model.exception;

public class InvalidPetBreed extends RuntimeException {
    public InvalidPetBreed(String message) {
        super(message);
    }
}
