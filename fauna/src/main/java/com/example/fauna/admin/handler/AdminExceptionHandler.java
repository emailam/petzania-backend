package com.example.fauna.admin.handler;

import com.example.fauna._common.handler.ApiExceptionHandler;
import com.example.fauna.admin.model.exception.AdminNotFound;
import com.example.fauna.admin.model.exception.AdminUsernameAlreadyExists;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

import java.util.Map;

@RestControllerAdvice
public class AdminExceptionHandler extends ApiExceptionHandler {

    @ExceptionHandler(AdminNotFound.class)
    public ResponseEntity<Map<String, Object>> handleAdminNotFound(AdminNotFound ex) {
        return buildErrorResponse(ex, HttpStatus.NOT_FOUND);
    }

    @ExceptionHandler(AdminUsernameAlreadyExists.class)
    public ResponseEntity<Map<String, Object>> handleAdminUsernameAlreadyExists(AdminUsernameAlreadyExists ex) {
        return buildErrorResponse(ex, HttpStatus.CONFLICT);
    }
}
