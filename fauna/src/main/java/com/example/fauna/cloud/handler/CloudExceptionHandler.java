package com.example.fauna.cloud.handler;

import com.example.fauna._common.handler.ApiExceptionHandler;
import com.example.fauna.cloud.model.exception.InvalidMediaFile;
import com.example.fauna.cloud.model.exception.MediaNotFound;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

import java.util.Map;

@RestControllerAdvice
public class CloudExceptionHandler extends ApiExceptionHandler {

    @ExceptionHandler(InvalidMediaFile.class)
    public ResponseEntity<Map<String, Object>> handleInvalidMediaFile(InvalidMediaFile ex) {
        return buildErrorResponse(ex, HttpStatus.BAD_REQUEST);
    }

    @ExceptionHandler(MediaNotFound.class)
    public ResponseEntity<Map<String, Object>> handleMediaNotFound(MediaNotFound ex) {
        return buildErrorResponse(ex, HttpStatus.NOT_FOUND);
    }
}
