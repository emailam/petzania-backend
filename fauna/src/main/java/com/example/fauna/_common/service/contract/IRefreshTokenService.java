package com.example.fauna._common.service;

public interface IRefreshTokenService {
    boolean saveToken(String token);

    boolean isTokenRevoked(String token);

    void deleteExpiredTokens();
}
