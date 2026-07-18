package com.example.fauna._common.service.contract;

public interface IRefreshTokenService {
    boolean saveToken(String token);

    boolean isTokenRevoked(String token);

    void deleteExpiredTokens();
}
