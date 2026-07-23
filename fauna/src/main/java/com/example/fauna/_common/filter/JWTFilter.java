package com.example.fauna._common.filter;

import com.example.fauna._common.model.exception.InvalidToken;
import com.example.fauna._common.service.contract.IPresenceService;
import com.example.fauna._common.service.contract.IRefreshTokenService;
import com.example.fauna._common.service.impl.JWTService;
import com.example.fauna._common.service.impl.MyUserDetailsService;
import com.example.fauna.admin.model.misc.AdminPrincipal;
import com.example.fauna.user.model.misc.UserPrincipal;
import io.jsonwebtoken.JwtException;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.AllArgsConstructor;
import org.springframework.context.ApplicationContext;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.web.authentication.WebAuthenticationDetailsSource;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.util.Objects;

import static com.example.fauna._common.constant.CommonConstants.*;

@AllArgsConstructor
@Component
public class JWTFilter extends OncePerRequestFilter {
    private final JWTService jwtService;
    private final ApplicationContext context;
    private final IRefreshTokenService refreshTokenService;
    private final IPresenceService presenceService;

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain filterChain) throws ServletException, IOException {
        // you get the token from the client side in the following format "Bearer Token"
        String authenticationHeader = request.getHeader(AUTHORIZATION_HEADER);
        String token = null;
        String email = null;
        String role = null;


        if (authenticationHeader != null && authenticationHeader.startsWith(STARTING_WITH_STRING)) {
            token = authenticationHeader.substring(START_INDEX);
            try {
                email = jwtService.extractEmail(token);
                role = jwtService.extractRole(token);
                // Refresh JWTs must not authenticate API requests (same claims otherwise).
                if (!jwtService.isAccessToken(token)) {
                    token = null;
                    email = null;
                    role = null;
                }
            } catch (JwtException | IllegalArgumentException ex) {
                // Malformed, expired, or unsigned token: leave the request unauthenticated so
                // Spring Security rejects protected endpoints with 401 instead of surfacing a 500.
                token = null;
            }

            if (token != null && refreshTokenService.isTokenRevoked(token)) {
                throw new InvalidToken("Token has been revoked");
            }
        }

        if (token != null && email != null && SecurityContextHolder.getContext().getAuthentication() == null) {
            if (Objects.equals(role, ROLE_USER)) {
                // User authentication
                UserPrincipal userDetails = (UserPrincipal) context.getBean(MyUserDetailsService.class).loadUserByEmail(email);
                userDetails.setGrantedAuthority(new SimpleGrantedAuthority(role));

                // Defensive: a soft-deleted account must not be able to use an unexpired token.
                if (!userDetails.isEnabled()) {
                    throw new InvalidToken("Account is no longer active");
                }
                if (userDetails.getUser().isBlocked()) {
                    throw new InvalidToken("Account is blocked");
                }

                if (jwtService.validateTokenForUser(token, userDetails)) {
                    UsernamePasswordAuthenticationToken authToken = new UsernamePasswordAuthenticationToken(userDetails, null, userDetails.getAuthorities());
                    authToken.setDetails(new WebAuthenticationDetailsSource().buildDetails(request));
                    SecurityContextHolder.getContext().setAuthentication(authToken);
                }
            } else if (Objects.equals(role, ROLE_ADMIN) || Objects.equals(role, ROLE_SUPER_ADMIN)) {
                // Admin authentication
                AdminPrincipal adminDetails = (AdminPrincipal) context.getBean(MyUserDetailsService.class).loadAdminByUsername(email);

                if (jwtService.validateTokenForAdmin(token, adminDetails)) {
                    UsernamePasswordAuthenticationToken authToken = new UsernamePasswordAuthenticationToken(adminDetails, null, adminDetails.getAuthorities());
                    authToken.setDetails(new WebAuthenticationDetailsSource().buildDetails(request));
                    SecurityContextHolder.getContext().setAuthentication(authToken);
                }
            }
        }

        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication != null && authentication.getPrincipal() instanceof UserPrincipal userPrincipal) {
            presenceService.touch(userPrincipal.getUserId());
        }

        filterChain.doFilter(request, response);
    }
}
