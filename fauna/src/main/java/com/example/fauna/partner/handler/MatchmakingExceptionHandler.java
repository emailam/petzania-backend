package com.example.fauna.partner.handler;

import com.example.fauna._common.handler.ApiExceptionHandler;
import com.example.fauna.partner.model.exception.LocationRequired;
import com.example.fauna.partner.model.exception.PartnerProfileNotFound;
import com.example.fauna.partner.model.exception.PartnerRequestNotAllowed;
import com.example.fauna.partner.model.exception.PartnerRequestNotFound;
import com.example.fauna.partner.model.exception.PetAlreadyMatched;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

import java.util.Map;

@RestControllerAdvice
public class MatchmakingExceptionHandler extends ApiExceptionHandler {

    @ExceptionHandler(PartnerProfileNotFound.class)
    public ResponseEntity<Map<String, Object>> handlePartnerProfileNotFound(PartnerProfileNotFound ex) {
        return buildErrorResponse(ex, HttpStatus.NOT_FOUND);
    }

    @ExceptionHandler(PartnerRequestNotFound.class)
    public ResponseEntity<Map<String, Object>> handlePartnerRequestNotFound(PartnerRequestNotFound ex) {
        return buildErrorResponse(ex, HttpStatus.NOT_FOUND);
    }

    @ExceptionHandler(PartnerRequestNotAllowed.class)
    public ResponseEntity<Map<String, Object>> handlePartnerRequestNotAllowed(PartnerRequestNotAllowed ex) {
        return buildErrorResponse(ex, HttpStatus.BAD_REQUEST);
    }

    @ExceptionHandler(PetAlreadyMatched.class)
    public ResponseEntity<Map<String, Object>> handlePetAlreadyMatched(PetAlreadyMatched ex) {
        return buildErrorResponse(ex, HttpStatus.CONFLICT);
    }

    @ExceptionHandler(LocationRequired.class)
    public ResponseEntity<Map<String, Object>> handleLocationRequired(LocationRequired ex) {
        return buildErrorResponse(ex, HttpStatus.BAD_REQUEST);
    }
}
