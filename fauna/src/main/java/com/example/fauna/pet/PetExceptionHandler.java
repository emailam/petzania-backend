package com.example.fauna.pet;

import com.example.fauna._common.handler.ApiExceptionHandler;
import com.example.fauna.pet.model.exception.InvalidPetBreed;
import com.example.fauna.pet.model.exception.PetLimitExceeded;
import com.example.fauna.pet.model.exception.PetNotFound;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

import java.util.Map;

@RestControllerAdvice
public class PetExceptionHandler extends ApiExceptionHandler {

    @ExceptionHandler(PetNotFound.class)
    public ResponseEntity<Map<String, Object>> handlePetNotFound(PetNotFound ex) {
        return buildErrorResponse(ex, HttpStatus.NOT_FOUND);
    }

    @ExceptionHandler(PetLimitExceeded.class)
    public ResponseEntity<Map<String, Object>> handlePetLimitExceeded(PetLimitExceeded ex) {
        return buildErrorResponse(ex, HttpStatus.CONFLICT);
    }

    @ExceptionHandler(InvalidPetBreed.class)
    public ResponseEntity<Map<String, Object>> handleInvalidPetBreed(InvalidPetBreed ex) {
        return buildErrorResponse(ex, HttpStatus.BAD_REQUEST);
    }
}
