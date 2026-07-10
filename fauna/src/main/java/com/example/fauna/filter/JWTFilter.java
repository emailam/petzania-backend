package com.example.fauna.filter;

import com.example.fauna.exception.authenticationAndVerificattion.InvalidToken;
import com.example.fauna.model.entity.principal.AdminPrincipal;
import com.example.fauna.model.entity.principal.UserPrincipal;
import com.example.fauna.service._impl.user_management.JWTService;
import com.example.fauna.service._impl.user_management.MyUserDetailsService;
import com.example.fauna.service.user_management.IPresenceService;
import com.example.fauna.service.user_management.IRefreshTokenService;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.AllArgsConstructor;
import lombok.extern.slf4j.Slf4j;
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

import static com.example.fauna.constant.Constants.*;

@AllArgsConstructor
@Component
@Slf4j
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
            email = jwtService.extractEmail(token);
            role = jwtService.extractRole(token);


            // if user tries to send refresh token to access the resources
            if (refreshTokenService.isTokenRevoked(token)) {
                throw new InvalidToken("User uses refresh token to access resources");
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

                log.info("this is the user details " + userDetails.getEmail());
                if (jwtService.validateTokenForUser(token, userDetails)) {
                    UsernamePasswordAuthenticationToken authToken = new UsernamePasswordAuthenticationToken(userDetails, null, userDetails.getAuthorities());
                    authToken.setDetails(new WebAuthenticationDetailsSource().buildDetails(request));
                    SecurityContextHolder.getContext().setAuthentication(authToken);
                }
            } else if (Objects.equals(role, ROLE_ADMIN) || Objects.equals(role, ROLE_SUPER_ADMIN)) {
                // Admin authentication
                AdminPrincipal adminDetails = (AdminPrincipal) context.getBean(MyUserDetailsService.class).loadAdminByUsername(email);
                adminDetails.setGrantedAuthority(new SimpleGrantedAuthority(role));

                log.info("this is the admin details " + adminDetails.getUsername());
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
