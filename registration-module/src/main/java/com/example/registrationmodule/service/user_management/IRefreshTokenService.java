package com.example.registrationmodule.service.user_management;

public interface IRefreshTokenService {
    boolean saveToken(String token);

    boolean isTokenRevoked(String token);

    void deleteExpiredTokens();
}
