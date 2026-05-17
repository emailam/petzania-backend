package com.example.registrationmodule.exception.petpost;

// 404 not found
public class PetPostInterestNotFound extends RuntimeException {
    public PetPostInterestNotFound(String message) {
        super(message);
    }
}
