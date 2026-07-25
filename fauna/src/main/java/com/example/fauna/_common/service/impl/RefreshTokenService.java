package com.example.fauna._common.service.impl;

import com.example.fauna._common.model.entity.RevokedToken;
import com.example.fauna._common.model.enums.RevokedTokenType;
import com.example.fauna._common.repository.RevokedTokenRepository;
import com.example.fauna._common.service.contract.IRefreshTokenService;
import jakarta.transaction.Transactional;
import lombok.AllArgsConstructor;
import org.springframework.cache.annotation.CacheEvict;
import org.springframework.cache.annotation.CachePut;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;

import java.util.Date;

import static com.example.fauna._common.constant.CommonConstants.JWT_TYP_ACCESS;
import static com.example.fauna._common.constant.CommonConstants.REVOKED_TOKENS_CACHE_NAME;

@Service
@Transactional
@AllArgsConstructor
public class RefreshTokenService implements IRefreshTokenService {
    private final RevokedTokenRepository revokedTokenRepository;
    private final JWTService jwtService;

    @Override
    @CachePut(value = REVOKED_TOKENS_CACHE_NAME, key = "#token", unless = "#result == null")
    public boolean saveToken(String token) {
        Date expirationTime = jwtService.extractExpiration(token);
        RevokedToken revokedToken = new RevokedToken();
        revokedToken.setToken(token);
        revokedToken.setTokenType(resolveType(token));
        revokedToken.setExpirationTime(expirationTime);

        revokedTokenRepository.save(revokedToken);
        return true;
    }

    @Override
    @Cacheable(value = REVOKED_TOKENS_CACHE_NAME, key = "#token", unless = "#result == null")
    public boolean isTokenRevoked(String token) {
        return revokedTokenRepository.findByToken(token).isPresent();
    }

    @Override
    @Scheduled(cron = "0 0 0 * * ?")
    @CacheEvict(value = REVOKED_TOKENS_CACHE_NAME, allEntries = true)
    public void deleteExpiredTokens() {
        revokedTokenRepository.deleteByExpirationTimeBefore(new Date());
    }

    private RevokedTokenType resolveType(String token) {
        try {
            return JWT_TYP_ACCESS.equals(jwtService.extractTyp(token))
                    ? RevokedTokenType.ACCESS
                    : RevokedTokenType.REFRESH;
        } catch (RuntimeException ex) {
            return RevokedTokenType.REFRESH;
        }
    }
}
