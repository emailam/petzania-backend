package com.example.fauna.chat.handler;

import com.example.fauna._common.handler.ApiExceptionHandler;
import com.example.fauna.chat.model.exception.ChatNotFound;
import com.example.fauna.chat.model.exception.UserChatNotFound;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

import java.util.Map;

@RestControllerAdvice
public class ChatExceptionHandler extends ApiExceptionHandler {

    @ExceptionHandler(UserChatNotFound.class)
    public ResponseEntity<Map<String, Object>> handleUserChatNotFound(UserChatNotFound ex) {
        return buildErrorResponse(ex, HttpStatus.NOT_FOUND);
    }

    @ExceptionHandler(ChatNotFound.class)
    public ResponseEntity<Map<String, Object>> handleChatNotFound(ChatNotFound ex) {
        return buildErrorResponse(ex, HttpStatus.NOT_FOUND);
    }
}
