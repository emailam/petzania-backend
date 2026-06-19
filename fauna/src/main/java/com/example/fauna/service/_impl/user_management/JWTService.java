package com.example.fauna.service._impl.user_management;

import com.example.fauna.model.entity.principal.AdminPrincipal;
import com.example.fauna.model.entity.principal.UserPrincipal;
import io.jsonwebtoken.Claims;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.io.Decoders;
import io.jsonwebtoken.security.Keys;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.security.Key;
import java.util.Date;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import java.util.function.Function;

import static com.example.fauna.constant.Constants.ROLE_ADMIN;
import static com.example.fauna.constant.Constants.ROLE_SUPER_ADMIN;
import static com.example.fauna.constant.Constants.STARTING_WITH_STRING;
import static com.example.fauna.constant.Constants.START_INDEX;

@Service
@Slf4j
public class JWTService {
    @Value("${spring.jwt.secret-key}")
    private String secretKey;

    @Value("${spring.access.token.expiration}")
    private long ACCESS_TOKEN_EXPIRATION; // 15 minutes

    @Value("${spring.refresh.token.expiration}")
    private long REFRESH_TOKEN_EXPIRATION; // 1 day


    public String generateAccessToken(String email, String role) {
        return generateToken(email, role, ACCESS_TOKEN_EXPIRATION);
    }

    public String generateRefreshToken(String email, String role) {
        return generateToken(email, role, REFRESH_TOKEN_EXPIRATION);
    }

    public String generateToken(String email, String role, long expiration) {
        Map<String, Object> claims = new HashMap<>();
        claims.put("role", role);
        claims.put("jti", UUID.randomUUID().toString());
        return Jwts.builder()
                .setClaims(claims)
                .setSubject(email)
                .setIssuedAt(new Date())
                .setExpiration(new Date(System.currentTimeMillis() + expiration))
                .signWith(getKey()) // data signature
                .compact();
    }

    public Key getKey() {
        // Replace with a secure key
        byte[] keyBytes = Decoders.BASE64.decode(secretKey);
        return Keys.hmacShaKeyFor(keyBytes);
    }

    public String extractEmail(String token) {
        return extractClaim(token, Claims::getSubject);
    }

    public String extractRole(String token) {
        Claims claims = extractAllClaims(token);
        return claims.get("role", String.class);
    }

    private <T> T extractClaim(String token, Function<Claims, T> claimResolver) {
        final Claims claims = extractAllClaims(token);
        return claimResolver.apply(claims);
    }

    private Claims extractAllClaims(String token) {
        return Jwts.parserBuilder()
                .setSigningKey(getKey())
                .build()
                .parseClaimsJws(token)
                .getBody();
    }

    public boolean validateTokenForUser(String token, UserPrincipal userDetails) {
        final String extractedEmail = extractEmail(token);
        if (extractedEmail.equals(userDetails.getEmail()) && !isTokenExpired(token)) {
            return true;
        } else {
            return false;
        }
    }

    public boolean validateTokenForAdmin(String token, AdminPrincipal adminDetails) {
        final String extractedUsername = extractEmail(token);
        if (extractedUsername.equals(adminDetails.getUsername()) && !isTokenExpired(token)) {
            return true;
        } else {
            return false;
        }
    }


    public boolean isTokenExpired(String token) {
        try {
            return extractExpiration(token).before(new Date());
        } catch (io.jsonwebtoken.ExpiredJwtException ex) {
            // If the JWT is expired
            log.error("This token {} is expired", token);
            return true;
        }
    }

    public Date extractExpiration(String token) {
        return extractClaim(token, Claims::getExpiration);
    }

    public String extractTokenFromHeader(String authorizationHeader) {
        if (authorizationHeader != null && authorizationHeader.startsWith(STARTING_WITH_STRING)) {
            return authorizationHeader.substring(START_INDEX);
        }
        return null;
    }

    public boolean isValidAdminAccessToken(String token) {
        try {
            String role = extractRole(token);
            if (!java.util.Objects.equals(role, ROLE_ADMIN) && !java.util.Objects.equals(role, ROLE_SUPER_ADMIN)) {
                return false;
            }
            return !isTokenExpired(token);
        } catch (Exception e) {
            log.debug("Invalid admin access token", e);
            return false;
        }
    }
}
