package com.example.fauna.user;

import com.example.fauna._common.handler.ApiExceptionHandler;
import com.example.fauna.user.model.exception.EmailAlreadyExists;
import com.example.fauna.user.model.exception.EmailNotSent;
import com.example.fauna.user.model.exception.ExpiredOTP;
import com.example.fauna.user.model.exception.InvalidOTPCode;
import com.example.fauna.user.model.exception.InvalidUserCredentials;
import com.example.fauna.user.model.exception.UserAlreadyLoggedOut;
import com.example.fauna.user.model.exception.UserAlreadySystematicallyBlocked;
import com.example.fauna.user.model.exception.UserAlreadySystematicallyUnblocked;
import com.example.fauna.user.model.exception.UserAlreadyVerified;
import com.example.fauna.user.model.exception.UserIsSystematicallyBlocked;
import com.example.fauna.user.model.exception.UserNotFound;
import com.example.fauna.user.model.exception.UserNotVerified;
import com.example.fauna.user.model.exception.UserUsernameAlreadyExists;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

import java.util.Map;

@RestControllerAdvice
public class UserExceptionHandler extends ApiExceptionHandler {

    @ExceptionHandler(EmailAlreadyExists.class)
    public ResponseEntity<Map<String, Object>> handleEmailAlreadyExists(EmailAlreadyExists ex) {
        return buildErrorResponse(ex, HttpStatus.CONFLICT);
    }

    @ExceptionHandler(EmailNotSent.class)
    public ResponseEntity<Map<String, Object>> handleEmailNotSent(EmailNotSent ex) {
        return buildErrorResponse(ex, HttpStatus.INTERNAL_SERVER_ERROR);
    }

    @ExceptionHandler(ExpiredOTP.class)
    public ResponseEntity<Map<String, Object>> handleExpiredOTP(ExpiredOTP ex) {
        return buildErrorResponse(ex, HttpStatus.BAD_REQUEST);
    }

    @ExceptionHandler(InvalidOTPCode.class)
    public ResponseEntity<Map<String, Object>> handleInvalidOTPCode(InvalidOTPCode ex) {
        return buildErrorResponse(ex, HttpStatus.BAD_REQUEST);
    }

    @ExceptionHandler(InvalidUserCredentials.class)
    public ResponseEntity<Map<String, Object>> handleInvalidUserCredentials(InvalidUserCredentials ex) {
        return buildErrorResponse(ex, HttpStatus.UNAUTHORIZED);
    }

    @ExceptionHandler(UserAlreadySystematicallyBlocked.class)
    public ResponseEntity<Map<String, Object>> handleUserAlreadySystematicallyBlocked(UserAlreadySystematicallyBlocked ex) {
        return buildErrorResponse(ex, HttpStatus.CONFLICT);
    }

    @ExceptionHandler(UserAlreadyLoggedOut.class)
    public ResponseEntity<Map<String, Object>> handleUserAlreadyLoggedOut(UserAlreadyLoggedOut ex) {
        return buildErrorResponse(ex, HttpStatus.CONFLICT);
    }

    @ExceptionHandler(UserAlreadySystematicallyUnblocked.class)
    public ResponseEntity<Map<String, Object>> handleUserAlreadySystematicallyUnblocked(UserAlreadySystematicallyUnblocked ex) {
        return buildErrorResponse(ex, HttpStatus.CONFLICT);
    }

    @ExceptionHandler(UserAlreadyVerified.class)
    public ResponseEntity<Map<String, Object>> handleUserAlreadyVerified(UserAlreadyVerified ex) {
        return buildErrorResponse(ex, HttpStatus.CONFLICT);
    }

    @ExceptionHandler(UserNotFound.class)
    public ResponseEntity<Map<String, Object>> handleUserNotFound(UserNotFound ex) {
        return buildErrorResponse(ex, HttpStatus.NOT_FOUND);
    }

    @ExceptionHandler(UserIsSystematicallyBlocked.class)
    public ResponseEntity<Map<String, Object>> handleUserIsSystematicallyBlocked(UserIsSystematicallyBlocked ex) {
        return buildErrorResponse(ex, HttpStatus.FORBIDDEN);
    }

    @ExceptionHandler(UserUsernameAlreadyExists.class)
    public ResponseEntity<Map<String, Object>> handleUserUsernameAlreadyExists(UserUsernameAlreadyExists ex) {
        return buildErrorResponse(ex, HttpStatus.CONFLICT);
    }

    @ExceptionHandler(UserNotVerified.class)
    public ResponseEntity<Map<String, Object>> handleUserNotVerified(UserNotVerified ex) {
        return buildErrorResponse(ex, HttpStatus.UNAUTHORIZED);
    }
}
