package com.example.fauna.chat.handler;

import com.example.fauna._common.handler.ApiExceptionHandler;
import com.example.fauna.chat.model.exception.InvalidMessageStatusTransition;
import com.example.fauna.chat.model.exception.MessageNotFound;
import com.example.fauna.chat.model.exception.MessageNotUpdatable;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

import java.util.Map;

@RestControllerAdvice
public class MessageExceptionHandler extends ApiExceptionHandler {

    @ExceptionHandler(MessageNotFound.class)
    public ResponseEntity<Map<String, Object>> handleMessageNotFound(MessageNotFound ex) {
        return buildErrorResponse(ex, HttpStatus.NOT_FOUND);
    }

    @ExceptionHandler(MessageNotUpdatable.class)
    public ResponseEntity<Map<String, Object>> handleMessageNotUpdatable(MessageNotUpdatable ex) {
        return buildErrorResponse(ex, HttpStatus.BAD_REQUEST);
    }

    @ExceptionHandler(InvalidMessageStatusTransition.class)
    public ResponseEntity<Map<String, Object>> handleInvalidMessageStatusTransition(InvalidMessageStatusTransition ex) {
        return buildErrorResponse(ex, HttpStatus.BAD_REQUEST);
    }
}
