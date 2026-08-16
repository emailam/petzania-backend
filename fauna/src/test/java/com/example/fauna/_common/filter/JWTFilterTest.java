package com.example.fauna._common.filter;

import com.example.fauna._common.service.contract.IPresenceService;
import com.example.fauna._common.service.contract.IRefreshTokenService;
import com.example.fauna._common.service.impl.JWTService;
import com.example.fauna._common.service.impl.MyUserDetailsService;
import com.example.fauna.admin.model.entity.Admin;
import com.example.fauna.admin.model.enums.AdminRole;
import com.example.fauna.admin.model.misc.AdminPrincipal;
import com.example.fauna.user.model.entity.User;
import com.example.fauna.user.model.misc.UserPrincipal;
import jakarta.servlet.FilterChain;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.Mock;
import org.mockito.MockitoAnnotations;
import org.springframework.context.ApplicationContext;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;

import java.util.UUID;

import static com.example.fauna._common.constant.CommonConstants.AUTHORIZATION_HEADER;
import static com.example.fauna._common.constant.CommonConstants.STARTING_WITH_STRING;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class JWTFilterTest {

    @Mock
    JWTService jwtService;
    @Mock
    ApplicationContext applicationContext;
    @Mock
    MyUserDetailsService userDetailsService;
    @Mock
    IRefreshTokenService refreshTokenService;
    @Mock
    IPresenceService presenceService;
    @Mock
    HttpServletRequest request;
    @Mock
    HttpServletResponse response;
    @Mock
    FilterChain chain;

    JWTFilter filter;

    @BeforeEach
    void setUp() {
        MockitoAnnotations.openMocks(this);
        filter = new JWTFilter(jwtService, applicationContext, refreshTokenService, presenceService);
        when(refreshTokenService.isTokenRevoked(anyString())).thenReturn(false);
        SecurityContextHolder.clearContext();
    }

    @AfterEach
    void tearDown() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void shouldAuthenticateAsUser() throws Exception {
        String token = "valid-user-token";
        String email = "user@mail.com";

        when(request.getHeader(AUTHORIZATION_HEADER)).thenReturn(STARTING_WITH_STRING + token);
        when(jwtService.extractEmail(token)).thenReturn(email);
        when(jwtService.extractRole(token)).thenReturn("ROLE_USER");
        when(jwtService.isAccessToken(token)).thenReturn(true);

        User user = mock(User.class);
        UUID userId = UUID.randomUUID();
        when(user.getEmail()).thenReturn(email);
        when(user.getUserId()).thenReturn(userId);
        when(user.isBlocked()).thenReturn(false);
        when(user.getDeletedAt()).thenReturn(null);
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
        String username = "admin@mail.com";

        when(request.getHeader(AUTHORIZATION_HEADER)).thenReturn(STARTING_WITH_STRING + token);
        when(jwtService.extractEmail(token)).thenReturn(username);
        when(jwtService.extractRole(token)).thenReturn("ROLE_ADMIN");
        when(jwtService.isAccessToken(token)).thenReturn(true);

        Admin admin = mock(Admin.class);
        when(admin.getUsername()).thenReturn(username);
        when(admin.getRole()).thenReturn(AdminRole.ADMIN);
        AdminPrincipal adminPrincipal = new AdminPrincipal(admin);

        when(applicationContext.getBean(MyUserDetailsService.class)).thenReturn(userDetailsService);
        when(userDetailsService.loadAdminByUsername(username)).thenReturn(adminPrincipal);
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

        when(request.getHeader(AUTHORIZATION_HEADER)).thenReturn(STARTING_WITH_STRING + token);
        when(jwtService.extractEmail(token)).thenReturn(email);
        when(jwtService.extractRole(token)).thenReturn("ROLE_USER");
        when(jwtService.isAccessToken(token)).thenReturn(true);

        User user = mock(User.class);
        when(user.getEmail()).thenReturn(email);
        when(user.isBlocked()).thenReturn(false);
        when(user.getDeletedAt()).thenReturn(null);
        UserPrincipal userPrincipal = new UserPrincipal(user);

        when(applicationContext.getBean(MyUserDetailsService.class)).thenReturn(userDetailsService);
        when(userDetailsService.loadUserByEmail(email)).thenReturn(userPrincipal);
        when(jwtService.validateTokenForUser(token, userPrincipal)).thenReturn(false);

        filter.doFilterInternal(request, response, chain);

        assertNull(SecurityContextHolder.getContext().getAuthentication());
        verify(chain).doFilter(request, response);
    }

    @Test
    void shouldNotAuthenticateRefreshToken() throws Exception {
        String token = "refresh-token";
        when(request.getHeader(AUTHORIZATION_HEADER)).thenReturn(STARTING_WITH_STRING + token);
        when(jwtService.extractEmail(token)).thenReturn("user@mail.com");
        when(jwtService.extractRole(token)).thenReturn("ROLE_USER");
        when(jwtService.isAccessToken(token)).thenReturn(false);

        filter.doFilterInternal(request, response, chain);

        assertNull(SecurityContextHolder.getContext().getAuthentication());
        verify(userDetailsService, never()).loadUserByEmail(anyString());
        verify(chain).doFilter(request, response);
    }

    @Test
    void blockedUser_leavesRequestUnauthenticated() throws Exception {
        String token = "valid-user-token";
        String email = "user@mail.com";

        when(request.getHeader(AUTHORIZATION_HEADER)).thenReturn(STARTING_WITH_STRING + token);
        when(jwtService.extractEmail(token)).thenReturn(email);
        when(jwtService.extractRole(token)).thenReturn("ROLE_USER");
        when(jwtService.isAccessToken(token)).thenReturn(true);

        User user = mock(User.class);
        when(user.getEmail()).thenReturn(email);
        when(user.isBlocked()).thenReturn(true);
        when(user.getDeletedAt()).thenReturn(null);
        UserPrincipal userPrincipal = new UserPrincipal(user);

        when(applicationContext.getBean(MyUserDetailsService.class)).thenReturn(userDetailsService);
        when(userDetailsService.loadUserByEmail(email)).thenReturn(userPrincipal);

        filter.doFilterInternal(request, response, chain);

        assertNull(SecurityContextHolder.getContext().getAuthentication());
        verify(jwtService, never()).validateTokenForUser(token, userPrincipal);
        verify(presenceService, never()).touch(any());
        verify(chain).doFilter(request, response);
    }

    @Test
    void softDeletedUser_leavesRequestUnauthenticated() throws Exception {
        String token = "valid-user-token";
        String email = "gone@mail.com";

        when(request.getHeader(AUTHORIZATION_HEADER)).thenReturn(STARTING_WITH_STRING + token);
        when(jwtService.extractEmail(token)).thenReturn(email);
        when(jwtService.extractRole(token)).thenReturn("ROLE_USER");
        when(jwtService.isAccessToken(token)).thenReturn(true);
        when(applicationContext.getBean(MyUserDetailsService.class)).thenReturn(userDetailsService);
        when(userDetailsService.loadUserByEmail(email))
                .thenThrow(new com.example.fauna.user.model.exception.UserNotFound("gone"));

        filter.doFilterInternal(request, response, chain);

        assertNull(SecurityContextHolder.getContext().getAuthentication());
        verify(chain).doFilter(request, response);
    }
}
