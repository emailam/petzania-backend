package com.example.fauna.partner.handler;

import com.example.fauna._common.handler.ApiExceptionHandler;
import com.example.fauna.partner.model.exception.PartnerProfileNotFound;
import com.example.fauna.partner.model.exception.SwipeNotAllowed;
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

    @ExceptionHandler(SwipeNotAllowed.class)
    public ResponseEntity<Map<String, Object>> handleSwipeNotAllowed(SwipeNotAllowed ex) {
        return buildErrorResponse(ex, HttpStatus.BAD_REQUEST);
    }
}
