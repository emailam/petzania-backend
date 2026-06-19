package com.example.fauna.filter;

import com.example.fauna.model.entity.user_management.Admin;
import com.example.fauna.model.entity.principal.AdminPrincipal;
import com.example.fauna.model.entity.user_management.User;
import com.example.fauna.model.entity.principal.UserPrincipal;
import com.example.fauna.repository.user_management.RevokedRefreshTokenRepository;
import com.example.fauna.service._impl.user_management.JWTService;
import com.example.fauna.service._impl.user_management.MyUserDetailsService;
import com.example.fauna.service.user_management.IPresenceService;
import jakarta.servlet.FilterChain;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.Mock;
import org.mockito.MockitoAnnotations;
import org.springframework.context.ApplicationContext;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;

import java.util.Optional;
import java.util.UUID;

import static com.example.fauna.constant.Constants.AUTHORIZATION_HEADER;
import static com.example.fauna.constant.Constants.STARTING_WITH_STRING;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.*;

class JWTFilterTest {

    @Mock JWTService jwtService;
    @Mock ApplicationContext applicationContext;
    @Mock MyUserDetailsService userDetailsService;
    @Mock RevokedRefreshTokenRepository revokedRefreshTokenRepository;
    @Mock IPresenceService presenceService;
    @Mock HttpServletRequest request;
    @Mock HttpServletResponse response;
    @Mock FilterChain chain;

    JWTFilter filter;

    @BeforeEach
    void setUp() {
        MockitoAnnotations.openMocks(this);
        filter = new JWTFilter(jwtService, applicationContext, revokedRefreshTokenRepository, presenceService);
        when(revokedRefreshTokenRepository.findByToken(anyString())).thenReturn(Optional.empty());
        SecurityContextHolder.clearContext();
    }

    @Test
    void shouldAuthenticateAsUser() throws Exception {
        String token = "valid-user-token";
        String email = "user@mail.com";
        String role = "ROLE_USER";

        when(request.getHeader(AUTHORIZATION_HEADER)).thenReturn(STARTING_WITH_STRING + token);
        when(jwtService.extractEmail(token)).thenReturn(email);
        when(jwtService.extractRole(token)).thenReturn(role);

        User user = mock(User.class);
        UUID userId = UUID.randomUUID();
        when(user.getEmail()).thenReturn(email);
        when(user.getUserId()).thenReturn(userId);
        UserPrincipal userPrincipal = new UserPrincipal(user);

        when(applicationContext.getBean(MyUserDetailsService.class)).thenReturn(userDetailsService);
        when(userDetailsService.loadUserByEmail(email)).thenReturn(userPrincipal);
        when(jwtService.validateTokenForUser(token, userPrincipal)).thenReturn(true);

        filter.doFilterInternal(request, response, chain);

        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        assertNotNull(authentication);
        assertEquals(userPrincipal, authentication.getPrincipal());
        verify(presenceService).touch(userId);

        verify(chain).doFilter(request, response);
    }

    @Test
    void shouldAuthenticateAsAdmin() throws Exception {
        String token = "valid-admin-token";
        String email = "admin@mail.com";
        String role = "ROLE_ADMIN";

        when(request.getHeader(AUTHORIZATION_HEADER)).thenReturn(STARTING_WITH_STRING + token);
        when(jwtService.extractEmail(token)).thenReturn(email);
        when(jwtService.extractRole(token)).thenReturn(role);

        Admin admin = mock(Admin.class);
        when(admin.getUsername()).thenReturn(email);
        AdminPrincipal adminPrincipal = new AdminPrincipal(admin);

        when(applicationContext.getBean(MyUserDetailsService.class)).thenReturn(userDetailsService);
        when(userDetailsService.loadAdminByUsername(email)).thenReturn(adminPrincipal);
        when(jwtService.validateTokenForAdmin(token, adminPrincipal)).thenReturn(true);

        filter.doFilterInternal(request, response, chain);

        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        assertNotNull(authentication);
        assertEquals(adminPrincipal, authentication.getPrincipal());
        verify(presenceService, never()).touch(any());
        verify(chain).doFilter(request, response);
    }

    @Test
    void shouldNotAuthenticateWhenHeaderMissing() throws Exception {
        when(request.getHeader(AUTHORIZATION_HEADER)).thenReturn(null);

        filter.doFilterInternal(request, response, chain);

        assertNull(SecurityContextHolder.getContext().getAuthentication());
        verify(chain).doFilter(request, response);
    }

    @Test
    void shouldNotAuthenticateWithInvalidHeader() throws Exception {
        when(request.getHeader(AUTHORIZATION_HEADER)).thenReturn("invalidheader");

        filter.doFilterInternal(request, response, chain);

        assertNull(SecurityContextHolder.getContext().getAuthentication());
        verify(chain).doFilter(request, response);
    }

    @Test
    void shouldNotAuthenticateIfTokenInvalid() throws Exception {
        String token = "token";
        String email = "user@mail.com";
        String role = "ROLE_USER";

        when(request.getHeader(AUTHORIZATION_HEADER)).thenReturn(STARTING_WITH_STRING + token);
        when(jwtService.extractEmail(token)).thenReturn(email);
        when(jwtService.extractRole(token)).thenReturn(role);

        User user = mock(User.class);
        when(user.getEmail()).thenReturn(email);
        UserPrincipal userPrincipal = new UserPrincipal(user);

        when(applicationContext.getBean(MyUserDetailsService.class)).thenReturn(userDetailsService);
        when(userDetailsService.loadUserByEmail(email)).thenReturn(userPrincipal);
        when(jwtService.validateTokenForUser(token, userPrincipal)).thenReturn(false);

        filter.doFilterInternal(request, response, chain);

        assertNull(SecurityContextHolder.getContext().getAuthentication());
        verify(chain).doFilter(request, response);
    }
}
