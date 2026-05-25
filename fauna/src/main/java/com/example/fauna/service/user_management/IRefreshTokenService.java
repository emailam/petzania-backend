package com.example.fauna.service.user_management;

public interface IRefreshTokenService {
    boolean saveToken(String token);

    boolean isTokenRevoked(String token);

    void deleteExpiredTokens();
}
