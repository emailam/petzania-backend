package com.example.registrationmodule.exception.petpost;

// 404 not found
public class PetPostNotFound extends RuntimeException {
    public PetPostNotFound(String message) {
        super(message);
    }
}
