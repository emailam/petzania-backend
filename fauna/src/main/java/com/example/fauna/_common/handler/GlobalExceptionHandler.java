package com.example.fauna._common.handler;

import com.example.fauna._common.model.exception.RateLimitExceeded;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

import java.util.Map;

/**
 * Cross-cutting handlers only. Do <b>not</b> add {@code @ExceptionHandler(Exception.class)} here:
 * Spring picks the first matching {@code @ControllerAdvice} by order, and every advice defaults
 * to the same order — a catch-all races module handlers (PetNotFound→404 etc.) and often wins in CI
 * as 400.
 */
@RestControllerAdvice
@Slf4j
public class GlobalExceptionHandler extends ApiExceptionHandler {

    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ResponseEntity<Map<String, Object>> handleValidationExceptions(MethodArgumentNotValidException ex) {
        return buildValidationErrorResponse(ex);
    }

    @ExceptionHandler(RateLimitExceeded.class)
    public ResponseEntity<Map<String, Object>> handleRateLimitExceeded(RateLimitExceeded ex) {
        log.warn("rate limit");
        return buildErrorResponse(ex, HttpStatus.TOO_MANY_REQUESTS);
    }

    @ExceptionHandler(IllegalAccessException.class)
    public ResponseEntity<Map<String, Object>> handleIllegalAccessException(IllegalAccessException ex) {
        return buildErrorResponse(ex, HttpStatus.BAD_REQUEST);
    }
}
