package com.example.fauna.notification.handler;

import com.example.fauna._common.handler.ApiExceptionHandler;
import com.example.fauna.notification.model.exception.NotificationNotFound;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

import java.util.Map;

@RestControllerAdvice
public class NotificationExceptionHandler extends ApiExceptionHandler {

    @ExceptionHandler(NotificationNotFound.class)
    public ResponseEntity<Map<String, Object>> handleNotificationNotFound(NotificationNotFound ex) {
        return buildErrorResponse(ex, HttpStatus.NOT_FOUND);
    }
}
