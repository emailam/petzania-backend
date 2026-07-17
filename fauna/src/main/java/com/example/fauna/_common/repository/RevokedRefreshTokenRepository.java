package com.example.fauna._common;

import com.example.fauna._common.model.RevokedRefreshToken;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Date;
import java.util.Optional;
import java.util.UUID;

public interface RevokedRefreshTokenRepository extends JpaRepository<RevokedRefreshToken, UUID> {
    public Optional<RevokedRefreshToken> findByToken(String token);
    public void deleteByExpirationTimeBefore(Date date);
}
