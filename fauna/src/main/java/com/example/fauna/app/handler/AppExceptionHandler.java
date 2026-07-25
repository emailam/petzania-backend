package com.example.fauna.app.handler;

import com.example.fauna._common.handler.ApiExceptionHandler;
import com.example.fauna.app.model.exception.AppConfigNotFound;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

import java.util.Map;

@RestControllerAdvice
public class AppExceptionHandler extends ApiExceptionHandler {

    @ExceptionHandler(AppConfigNotFound.class)
    public ResponseEntity<Map<String, Object>> handleAppConfigNotFound(AppConfigNotFound ex) {
        return buildErrorResponse(ex, HttpStatus.NOT_FOUND);
    }
}
