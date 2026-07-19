package com.example.fauna.activity.handler;

import com.example.fauna._common.handler.ApiExceptionHandler;
import com.example.fauna.activity.model.exception.ActivityNotAllowed;
import com.example.fauna.activity.model.exception.ActivityNotFound;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

import java.util.Map;

@RestControllerAdvice
public class ActivityExceptionHandler extends ApiExceptionHandler {

    @ExceptionHandler(ActivityNotFound.class)
    public ResponseEntity<Map<String, Object>> handleActivityNotFound(ActivityNotFound ex) {
        return buildErrorResponse(ex, HttpStatus.NOT_FOUND);
    }

    @ExceptionHandler(ActivityNotAllowed.class)
    public ResponseEntity<Map<String, Object>> handleActivityNotAllowed(ActivityNotAllowed ex) {
        return buildErrorResponse(ex, HttpStatus.BAD_REQUEST);
    }
}
