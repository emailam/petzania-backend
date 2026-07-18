package com.example.fauna._common.util;

import com.example.fauna._common.model.exception.AuthenticatedUserNotFound;
import com.example.fauna.admin.model.misc.AdminPrincipal;
import com.example.fauna.user.model.misc.UserPrincipal;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class SecurityUtilsTest {

    @AfterEach
    void tearDown() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void getCurrentUser_ReturnsUserPrincipal() {
        UserPrincipal userPrincipal = mock(UserPrincipal.class);
        Authentication authentication = mock(Authentication.class);
        when(authentication.getPrincipal()).thenReturn(userPrincipal);
        SecurityContextHolder.getContext().setAuthentication(authentication);

        assertSame(userPrincipal, SecurityUtils.getCurrentUser());
    }

    @Test
    void getCurrentUser_ThrowsIfNoAuthentication() {
        SecurityContextHolder.clearContext();

        assertThrows(AuthenticatedUserNotFound.class, SecurityUtils::getCurrentUser);
    }

    @Test
    void getCurrentUser_ThrowsIfPrincipalIsNotUserPrincipal() {
        Authentication authentication = mock(Authentication.class);
        when(authentication.getPrincipal()).thenReturn("not-a-user-principal");
        SecurityContextHolder.getContext().setAuthentication(authentication);

        assertThrows(AuthenticatedUserNotFound.class, SecurityUtils::getCurrentUser);
    }

    @Test
    void isAdminActor_TrueForAdminPrincipal() {
        AdminPrincipal adminPrincipal = mock(AdminPrincipal.class);
        Authentication authentication = mock(Authentication.class);
        when(authentication.getPrincipal()).thenReturn(adminPrincipal);
        SecurityContextHolder.getContext().setAuthentication(authentication);

        assertTrue(SecurityUtils.isAdminActor());
    }

    @Test
    void isAdminActor_FalseWhenNoAuthentication() {
        SecurityContextHolder.clearContext();

        assertFalse(SecurityUtils.isAdminActor());
    }

    @Test
    void isAdminActor_FalseForUserPrincipal() {
        UserPrincipal userPrincipal = mock(UserPrincipal.class);
        Authentication authentication = mock(Authentication.class);
        when(authentication.getPrincipal()).thenReturn(userPrincipal);
        SecurityContextHolder.getContext().setAuthentication(authentication);

        assertFalse(SecurityUtils.isAdminActor());
    }
}
