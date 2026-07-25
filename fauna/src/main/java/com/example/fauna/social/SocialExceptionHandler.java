package com.example.fauna.social;

import com.example.fauna._common.handler.ApiExceptionHandler;
import com.example.fauna.social.model.exception.FollowingAlreadyExists;
import com.example.fauna.social.model.exception.FollowingDoesNotExist;
import com.example.fauna.social.model.exception.SocialBlockingAlreadyExist;
import com.example.fauna.social.model.exception.SocialBlockingDoesNotExist;
import com.example.fauna.social.model.exception.SocialBlockingExist;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

import java.util.Map;

@RestControllerAdvice
public class SocialExceptionHandler extends ApiExceptionHandler {

    @ExceptionHandler(SocialBlockingExist.class)
    public ResponseEntity<Map<String, Object>> handleSocialBlockingExist(SocialBlockingExist ex) {
        return buildErrorResponse(ex, HttpStatus.FORBIDDEN);
    }

    @ExceptionHandler(FollowingAlreadyExists.class)
    public ResponseEntity<Map<String, Object>> handleFollowingAlreadyExists(FollowingAlreadyExists ex) {
        return buildErrorResponse(ex, HttpStatus.CONFLICT);
    }

    @ExceptionHandler(FollowingDoesNotExist.class)
    public ResponseEntity<Map<String, Object>> handleFollowingDoesNotExist(FollowingDoesNotExist ex) {
        return buildErrorResponse(ex, HttpStatus.NOT_FOUND);
    }

    @ExceptionHandler(SocialBlockingDoesNotExist.class)
    public ResponseEntity<Map<String, Object>> handleSocialBlockingDoesNotExist(SocialBlockingDoesNotExist ex) {
        return buildErrorResponse(ex, HttpStatus.NOT_FOUND);
    }

    @ExceptionHandler(SocialBlockingAlreadyExist.class)
    public ResponseEntity<Map<String, Object>> handleSocialBlockingAlreadyExist(SocialBlockingAlreadyExist ex) {
        return buildErrorResponse(ex, HttpStatus.CONFLICT);
    }
}
