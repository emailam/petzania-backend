package com.example.fauna.service._impl.user_management;

import com.example.fauna.model.entity.user_management.RevokedRefreshToken;
import com.example.fauna.repository.user_management.RevokedRefreshTokenRepository;
import com.example.fauna.service.user_management.IRefreshTokenService;
import jakarta.transaction.Transactional;
import lombok.AllArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.cache.annotation.CacheEvict;
import org.springframework.cache.annotation.CachePut;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;

import java.util.Date;

import static com.example.fauna.constant.Constants.REVOKED_TOKENS_CACHE_NAME;

@Service
@Transactional
@AllArgsConstructor
@Slf4j
public class RefreshTokenService implements IRefreshTokenService {
    private final RevokedRefreshTokenRepository revokedRefreshTokenRepository;
    private final JWTService jwtService;

    @Override
    @CachePut(value = REVOKED_TOKENS_CACHE_NAME, key = "#token", unless = "#result == null")
    public boolean saveToken(String token) {
        log.info("Saving in the database");
        Date expirationTime = jwtService.extractExpiration(token);
        RevokedRefreshToken revokedRefreshToken = new RevokedRefreshToken();
        revokedRefreshToken.setToken(token);
        revokedRefreshToken.setExpirationTime(expirationTime);

        revokedRefreshTokenRepository.save(revokedRefreshToken);
        return true;
    }

    @Override
    @Cacheable(value = REVOKED_TOKENS_CACHE_NAME, key = "#token", unless = "#result == null")
    public boolean isTokenRevoked(String token) {
        log.info("Fetching from database");
        return revokedRefreshTokenRepository.findByToken(token).isPresent();
    }

    @Override
    @Scheduled(cron = "0 0 0 * * ?") // Runs every 24 hours
    @CacheEvict(value = REVOKED_TOKENS_CACHE_NAME, allEntries = true)
    public void deleteExpiredTokens() {
        revokedRefreshTokenRepository.deleteByExpirationTimeBefore(new Date());
    }
}
