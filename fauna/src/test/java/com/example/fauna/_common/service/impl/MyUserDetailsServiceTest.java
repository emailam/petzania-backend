package com.example.fauna._common.service.impl;

import com.example.fauna.admin.model.entity.Admin;
import com.example.fauna.admin.model.exception.AdminNotFound;
import com.example.fauna.admin.model.misc.AdminPrincipal;
import com.example.fauna.admin.repository.AdminRepository;
import com.example.fauna.user.model.entity.User;
import com.example.fauna.user.model.exception.UserNotFound;
import com.example.fauna.user.model.misc.UserPrincipal;
import com.example.fauna.user.repository.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.Mock;
import org.mockito.MockitoAnnotations;
import org.springframework.security.core.userdetails.UsernameNotFoundException;

import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;

class MyUserDetailsServiceTest {

    @Mock
    private UserRepository userRepository;
    @Mock
    private AdminRepository adminRepository;

    private MyUserDetailsService userDetailsService;

    @BeforeEach
    void setUp() {
        MockitoAnnotations.openMocks(this);
        userDetailsService = new MyUserDetailsService(userRepository, adminRepository);
    }

    @Test
    void loadUserByUsername_FindsUser() {
        User user = User.builder().email("x@y.com").verified(true).isBlocked(false).build();
        when(userRepository.findByEmailIgnoreCase(eq("x@y.com"))).thenReturn(Optional.of(user));

        assertTrue(userDetailsService.loadUserByUsername("x@y.com") instanceof UserPrincipal);
    }

    @Test
    void loadUserByUsername_FindsAdmin() {
        when(userRepository.findByEmailIgnoreCase(anyString())).thenReturn(Optional.empty());
        Admin admin = Admin.builder().username("admin1").build();
        when(adminRepository.findByUsernameIgnoreCase(eq("admin1"))).thenReturn(Optional.of(admin));

        assertTrue(userDetailsService.loadUserByUsername("admin1") instanceof AdminPrincipal);
    }

    @Test
    void loadUserByUsername_UserOrAdminNotFound() {
        when(userRepository.findByEmailIgnoreCase(anyString())).thenReturn(Optional.empty());
        when(adminRepository.findByUsernameIgnoreCase(anyString())).thenReturn(Optional.empty());

        assertThrows(UsernameNotFoundException.class, () -> userDetailsService.loadUserByUsername("absent"));
    }

    @Test
    void loadAdminByUsername_NotFound_Throws() {
        when(adminRepository.findByUsernameIgnoreCase(anyString())).thenReturn(Optional.empty());

        assertThrows(AdminNotFound.class, () -> userDetailsService.loadAdminByUsername("noadmin"));
    }

    @Test
    void loadUserByEmail_NotFound_Throws() {
        when(userRepository.findByEmailIgnoreCase(anyString())).thenReturn(Optional.empty());

        assertThrows(UserNotFound.class, () -> userDetailsService.loadUserByEmail("noe"));
    }

    @Test
    void loadUserByEmail_ReturnsPrincipal() {
        User user = User.builder().email("mail@a.com").verified(true).isBlocked(false).build();
        when(userRepository.findByEmailIgnoreCase(eq("mail@a.com"))).thenReturn(Optional.of(user));

        assertTrue(userDetailsService.loadUserByEmail("mail@a.com") instanceof UserPrincipal);
    }
}
