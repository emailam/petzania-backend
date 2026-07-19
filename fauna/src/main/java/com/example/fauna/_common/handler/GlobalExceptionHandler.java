package com.example.fauna._common.handler;

import com.example.fauna._common.model.exception.RateLimitExceeded;
import lombok.extern.slf4j.Slf4j;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

import java.util.Map;

// Must be last: Spring picks the first matching @ControllerAdvice in order.
// Without LOWEST_PRECEDENCE, Exception.class can win over PetNotFound/etc. (CI vs local flake).
@Order(Ordered.LOWEST_PRECEDENCE)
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

    @ExceptionHandler(Exception.class)
    public ResponseEntity<Map<String, Object>> handleGeneralException(Exception ex) {
        log.error("unhandled", ex);
        return buildErrorResponse(ex, HttpStatus.BAD_REQUEST);
    }
}
