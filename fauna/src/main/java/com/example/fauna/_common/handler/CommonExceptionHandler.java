package com.example.fauna._common.handler;

import com.example.fauna._common.model.exception.AuthenticatedUserNotFound;
import com.example.fauna._common.model.exception.ForbiddenOperation;
import com.example.fauna._common.model.exception.InvalidOperation;
import com.example.fauna._common.model.exception.InvalidToken;
import com.example.fauna._common.model.exception.RefreshTokenNotValid;
import com.example.fauna._common.model.exception.UserAccessDenied;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

import java.util.Map;

@RestControllerAdvice
@Slf4j
public class CommonExceptionHandler extends ApiExceptionHandler {

    @ExceptionHandler(RefreshTokenNotValid.class)
    public ResponseEntity<Map<String, Object>> handleRefreshTokenNotValid(RefreshTokenNotValid ex) {
        log.warn("invalid refresh token");
        return buildErrorResponse(ex, HttpStatus.UNAUTHORIZED);
    }

    @ExceptionHandler(InvalidToken.class)
    public ResponseEntity<Map<String, Object>> handleInvalidToken(InvalidToken ex) {
        log.warn("invalid token");
        return buildErrorResponse(ex, HttpStatus.UNAUTHORIZED);
    }

    @ExceptionHandler(UserAccessDenied.class)
    public ResponseEntity<Map<String, Object>> handleUserAccessDenied(UserAccessDenied ex) {
        return buildErrorResponse(ex, HttpStatus.FORBIDDEN);
    }

    @ExceptionHandler(AuthenticatedUserNotFound.class)
    public ResponseEntity<Map<String, Object>> handleAuthenticatedUserNotFound(AuthenticatedUserNotFound ex) {
        return buildErrorResponse(ex, HttpStatus.NOT_FOUND);
    }

    @ExceptionHandler(InvalidOperation.class)
    public ResponseEntity<Map<String, Object>> handleInvalidOperation(InvalidOperation ex) {
        return buildErrorResponse(ex, HttpStatus.BAD_REQUEST);
    }

    @ExceptionHandler(ForbiddenOperation.class)
    public ResponseEntity<Map<String, Object>> handleForbiddenOperation(ForbiddenOperation ex) {
        return buildErrorResponse(ex, HttpStatus.FORBIDDEN);
    }
}
