package com.example.fauna._common.handler;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.MethodArgumentNotValidException;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

public abstract class ApiExceptionHandler {

    protected static final String STATUS = "status";
    protected static final String ERROR = "error";
    protected static final String MESSAGE = "message";
    protected static final String FIELD = "field";

    protected ResponseEntity<Map<String, Object>> buildErrorResponse(Exception ex, HttpStatus status) {
        Map<String, Object> errorResponse = new HashMap<>();
        errorResponse.put(STATUS, status.value());
        errorResponse.put(ERROR, status.getReasonPhrase());
        errorResponse.put(MESSAGE, ex.getMessage());
        return ResponseEntity.status(status).body(errorResponse);
    }

    protected ResponseEntity<Map<String, Object>> buildValidationErrorResponse(MethodArgumentNotValidException ex) {
        Map<String, Object> errorResponse = new HashMap<>();
        errorResponse.put(STATUS, HttpStatus.NOT_ACCEPTABLE.value());
        errorResponse.put(ERROR, HttpStatus.NOT_ACCEPTABLE.getReasonPhrase());

        List<Map<String, String>> errors = ex.getBindingResult()
                .getFieldErrors()
                .stream()
                .map(fieldError -> {
                    Map<String, String> errorDetails = new HashMap<>();
                    errorDetails.put(FIELD, fieldError.getField());
                    errorDetails.put(MESSAGE, fieldError.getDefaultMessage());
                    return errorDetails;
                })
                .toList();
        errorResponse.put(MESSAGE, errors);

        return ResponseEntity.status(HttpStatus.NOT_ACCEPTABLE).body(errorResponse);
    }
}
