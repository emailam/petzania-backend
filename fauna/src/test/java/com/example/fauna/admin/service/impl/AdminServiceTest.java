package com.example.fauna.admin.service.impl;

import com.example.fauna._common.model.dto.TokenDTO;
import com.example.fauna._common.model.exception.RefreshTokenNotValid;
import com.example.fauna._common.model.exception.UserAccessDenied;
import com.example.fauna._common.service.impl.JWTService;
import com.example.fauna._common.service.impl.RefreshTokenService;
import com.example.fauna.admin.model.dto.AdminDTO;
import com.example.fauna.admin.model.dto.AdminLogoutDTO;
import com.example.fauna.admin.model.dto.AdminResponseLoginDTO;
import com.example.fauna.admin.model.dto.LoginAdminDTO;
import com.example.fauna.admin.model.entity.Admin;
import com.example.fauna.admin.model.enums.AdminRole;
import com.example.fauna.admin.model.exception.AdminNotFound;
import com.example.fauna.admin.model.exception.AdminUsernameAlreadyExists;
import com.example.fauna.admin.model.misc.AdminPrincipal;
import com.example.fauna.admin.repository.AdminRepository;
import com.example.fauna.admin.service.contract.IAdminConversionService;
import io.jsonwebtoken.JwtException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.MockitoAnnotations;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class AdminServiceTest {
    @Mock private AdminRepository adminRepository;
    @Mock private AuthenticationManager authenticationManager;
    @Mock private JWTService jwtService;
    @Mock private RefreshTokenService refreshTokenService;
    @Mock private IAdminConversionService adminConversionService;
    @InjectMocks private AdminService adminService;

    @BeforeEach
    void setUp() {
        MockitoAnnotations.openMocks(this);
    }

    @Test
    void existsById_true() {
        UUID id = UUID.randomUUID();
        when(adminRepository.existsById(id)).thenReturn(true);
        assertTrue(adminService.existsById(id));
    }

    @Test
    void existsById_false() {
        UUID id = UUID.randomUUID();
        when(adminRepository.existsById(id)).thenReturn(false);
        assertFalse(adminService.existsById(id));
    }

    @Test
    void login_success() {
        LoginAdminDTO dto = new LoginAdminDTO();
        dto.setUsername("admin");
        dto.setPassword("pass");
        Admin admin = Admin.builder().adminId(UUID.randomUUID()).username("admin").password("pass").role(AdminRole.ADMIN).build();
        AdminPrincipal principal = new AdminPrincipal(admin);
        Authentication auth = mock(Authentication.class);
        when(authenticationManager.authenticate(any(UsernamePasswordAuthenticationToken.class))).thenReturn(auth);
        when(auth.getPrincipal()).thenReturn(principal);
        when(jwtService.generateAccessToken("admin", "ROLE_ADMIN")).thenReturn("access");
        when(jwtService.generateRefreshToken("admin", "ROLE_ADMIN")).thenReturn("refresh");
        AdminResponseLoginDTO result = adminService.login(dto);
        assertEquals("Successful login", result.getMessage());
        assertEquals("access", result.getTokenDTO().getAccessToken());
        assertEquals("refresh", result.getTokenDTO().getRefreshToken());
        assertEquals(admin.getAdminId(), result.getAdminId());
    }

    @Test
    void login_superAdmin_usesRoleSuperAdmin() {
        LoginAdminDTO dto = new LoginAdminDTO();
        dto.setUsername("super");
        dto.setPassword("pass");
        Admin admin = Admin.builder().adminId(UUID.randomUUID()).username("super").password("pass").role(AdminRole.SUPER_ADMIN).build();
        AdminPrincipal principal = new AdminPrincipal(admin);
        Authentication auth = mock(Authentication.class);
        when(authenticationManager.authenticate(any(UsernamePasswordAuthenticationToken.class))).thenReturn(auth);
        when(auth.getPrincipal()).thenReturn(principal);
        when(jwtService.generateAccessToken("super", "ROLE_SUPER_ADMIN")).thenReturn("access");
        when(jwtService.generateRefreshToken("super", "ROLE_SUPER_ADMIN")).thenReturn("refresh");

        AdminResponseLoginDTO result = adminService.login(dto);

        assertEquals("access", result.getTokenDTO().getAccessToken());
        verify(jwtService).generateAccessToken("super", "ROLE_SUPER_ADMIN");
        verify(jwtService).generateRefreshToken("super", "ROLE_SUPER_ADMIN");
    }

    @Test
    void login_badCredentials_throws() {
        LoginAdminDTO dto = new LoginAdminDTO();
        dto.setUsername("admin");
        dto.setPassword("wrong");
        when(authenticationManager.authenticate(any(UsernamePasswordAuthenticationToken.class)))
                .thenThrow(new BadCredentialsException("Bad credentials"));
        assertThrows(BadCredentialsException.class, () -> adminService.login(dto));
    }

    @Test
    void refreshToken_success() {
        String refreshToken = "refresh";
        Admin admin = Admin.builder().adminId(UUID.randomUUID()).username("admin").password("pass").role(AdminRole.ADMIN).build();
        when(jwtService.isRefreshToken(refreshToken)).thenReturn(true);
        when(refreshTokenService.isTokenRevoked(refreshToken)).thenReturn(false);
        when(jwtService.extractEmail(refreshToken)).thenReturn("admin");
        when(jwtService.extractRole(refreshToken)).thenReturn("ROLE_ADMIN");
        when(jwtService.isTokenExpired(refreshToken)).thenReturn(false);
        when(adminRepository.findByUsernameIgnoreCase("admin")).thenReturn(Optional.of(admin));
        when(jwtService.generateAccessToken("admin", "ROLE_ADMIN")).thenReturn("newAccess");
        TokenDTO result = adminService.refreshToken(refreshToken);
        assertEquals("newAccess", result.getAccessToken());
        assertEquals(refreshToken, result.getRefreshToken());
    }

    @Test
    void refreshToken_null_throws() {
        assertThrows(RefreshTokenNotValid.class, () -> adminService.refreshToken(null));
    }

    @Test
    void refreshToken_blank_throws() {
        assertThrows(RefreshTokenNotValid.class, () -> adminService.refreshToken("   "));
    }

    @Test
    void refreshToken_notRefreshTyp_throws() {
        when(jwtService.isRefreshToken("access")).thenReturn(false);
        assertThrows(RefreshTokenNotValid.class, () -> adminService.refreshToken("access"));
    }

    @Test
    void refreshToken_jwtException_throws() {
        when(jwtService.isRefreshToken("refresh")).thenReturn(true);
        when(refreshTokenService.isTokenRevoked("refresh")).thenReturn(false);
        when(jwtService.extractEmail("refresh")).thenThrow(new JwtException("bad"));
        assertThrows(RefreshTokenNotValid.class, () -> adminService.refreshToken("refresh"));
    }

    @Test
    void refreshToken_revoked_throws() {
        when(jwtService.isRefreshToken("refresh")).thenReturn(true);
        when(refreshTokenService.isTokenRevoked("refresh")).thenReturn(true);
        assertThrows(RefreshTokenNotValid.class, () -> adminService.refreshToken("refresh"));
    }

    @Test
    void refreshToken_expired_throws() {
        when(jwtService.isRefreshToken("refresh")).thenReturn(true);
        when(refreshTokenService.isTokenRevoked("refresh")).thenReturn(false);
        when(jwtService.extractEmail("refresh")).thenReturn("admin");
        when(jwtService.extractRole("refresh")).thenReturn("ROLE_ADMIN");
        when(jwtService.isTokenExpired("refresh")).thenReturn(true);
        assertThrows(RefreshTokenNotValid.class, () -> adminService.refreshToken("refresh"));
    }

    @Test
    void refreshToken_notFound_throws() {
        when(jwtService.isRefreshToken("refresh")).thenReturn(true);
        when(refreshTokenService.isTokenRevoked("refresh")).thenReturn(false);
        when(jwtService.extractEmail("refresh")).thenReturn("admin");
        when(jwtService.extractRole("refresh")).thenReturn("ROLE_ADMIN");
        when(jwtService.isTokenExpired("refresh")).thenReturn(false);
        when(adminRepository.findByUsernameIgnoreCase("admin")).thenReturn(Optional.empty());
        assertThrows(AdminNotFound.class, () -> adminService.refreshToken("refresh"));
    }

    @Test
    void getAllAdmins_returnsList() {
        Admin admin = Admin.builder().adminId(UUID.randomUUID()).username("admin").password("pass").role(AdminRole.ADMIN).build();
        AdminDTO dto = new AdminDTO();
        when(adminRepository.findAll()).thenReturn(List.of(admin));
        when(adminConversionService.mapToAdminDTO(admin)).thenReturn(dto);
        List<AdminDTO> result = adminService.getAllAdmins();
        assertEquals(1, result.size());
        assertEquals(dto, result.get(0));
    }

    @Test
    void getAllAdmins_empty() {
        when(adminRepository.findAll()).thenReturn(List.of());
        assertTrue(adminService.getAllAdmins().isEmpty());
    }

    @Test
    void logout_success() {
        AdminLogoutDTO dto = new AdminLogoutDTO("admin", "refresh");
        Admin admin = Admin.builder().username("admin").password("pass").role(AdminRole.ADMIN).build();
        AdminPrincipal principal = new AdminPrincipal(admin);
        when(jwtService.extractEmail("refresh")).thenReturn("admin");
        when(jwtService.extractRole("refresh")).thenReturn("ROLE_ADMIN");
        when(jwtService.isRefreshToken("refresh")).thenReturn(true);
        when(refreshTokenService.isTokenRevoked("refresh")).thenReturn(false);
        when(refreshTokenService.saveToken("refresh")).thenReturn(true);
        assertDoesNotThrow(() -> adminService.logout(dto, principal, null));
        verify(refreshTokenService).saveToken("refresh");
    }

    @Test
    void logout_blankRefresh_throws() {
        AdminLogoutDTO dto = new AdminLogoutDTO("admin", "  ");
        Admin admin = Admin.builder().username("admin").password("pass").role(AdminRole.ADMIN).build();
        assertThrows(RefreshTokenNotValid.class, () -> adminService.logout(dto, new AdminPrincipal(admin), null));
        verify(refreshTokenService, never()).saveToken(any());
    }

    @Test
    void logout_nonAdminRole_throws() {
        AdminLogoutDTO dto = new AdminLogoutDTO("admin", "refresh");
        Admin admin = Admin.builder().username("admin").password("pass").role(AdminRole.ADMIN).build();
        when(jwtService.extractEmail("refresh")).thenReturn("admin");
        when(jwtService.extractRole("refresh")).thenReturn("ROLE_USER");
        when(jwtService.isRefreshToken("refresh")).thenReturn(true);
        assertThrows(RefreshTokenNotValid.class, () -> adminService.logout(dto, new AdminPrincipal(admin), null));
        verify(refreshTokenService, never()).saveToken(any());
    }

    @Test
    void logout_jwtException_throws() {
        AdminLogoutDTO dto = new AdminLogoutDTO("admin", "refresh");
        Admin admin = Admin.builder().username("admin").password("pass").role(AdminRole.ADMIN).build();
        when(jwtService.extractEmail("refresh")).thenThrow(new JwtException("bad"));
        assertThrows(RefreshTokenNotValid.class, () -> adminService.logout(dto, new AdminPrincipal(admin), null));
        verify(refreshTokenService, never()).saveToken(any());
    }

    @Test
    void logout_withAccessToken_revokesBoth() {
        AdminLogoutDTO dto = new AdminLogoutDTO("admin", "refresh");
        Admin admin = Admin.builder().username("admin").password("pass").role(AdminRole.ADMIN).build();
        AdminPrincipal principal = new AdminPrincipal(admin);
        when(jwtService.extractEmail("refresh")).thenReturn("admin");
        when(jwtService.extractRole("refresh")).thenReturn("ROLE_ADMIN");
        when(jwtService.isRefreshToken("refresh")).thenReturn(true);
        when(refreshTokenService.isTokenRevoked("refresh")).thenReturn(false);
        when(refreshTokenService.saveToken("refresh")).thenReturn(true);
        when(jwtService.isAccessToken("access")).thenReturn(true);
        when(refreshTokenService.isTokenRevoked("access")).thenReturn(false);
        when(refreshTokenService.saveToken("access")).thenReturn(true);

        assertDoesNotThrow(() -> adminService.logout(dto, principal, "access"));

        verify(refreshTokenService).saveToken("refresh");
        verify(refreshTokenService).saveToken("access");
    }

    @Test
    void logout_subjectCaseInsensitive_ok() {
        AdminLogoutDTO dto = new AdminLogoutDTO("admin", "refresh");
        Admin admin = Admin.builder().username("admin").password("pass").role(AdminRole.ADMIN).build();
        AdminPrincipal principal = new AdminPrincipal(admin);
        when(jwtService.extractEmail("refresh")).thenReturn("Admin");
        when(jwtService.extractRole("refresh")).thenReturn("ROLE_SUPER_ADMIN");
        when(jwtService.isRefreshToken("refresh")).thenReturn(true);
        when(refreshTokenService.isTokenRevoked("refresh")).thenReturn(false);
        when(refreshTokenService.saveToken("refresh")).thenReturn(true);

        assertDoesNotThrow(() -> adminService.logout(dto, principal, null));
        verify(refreshTokenService).saveToken("refresh");
    }

    @Test
    void logout_alreadyRevoked_isIdempotent() {
        AdminLogoutDTO dto = new AdminLogoutDTO("admin", "refresh");
        Admin admin = Admin.builder().username("admin").password("pass").role(AdminRole.ADMIN).build();
        AdminPrincipal principal = new AdminPrincipal(admin);
        when(jwtService.extractEmail("refresh")).thenReturn("admin");
        when(jwtService.extractRole("refresh")).thenReturn("ROLE_ADMIN");
        when(jwtService.isRefreshToken("refresh")).thenReturn(true);
        when(refreshTokenService.isTokenRevoked("refresh")).thenReturn(true);
        assertDoesNotThrow(() -> adminService.logout(dto, principal, null));
        verify(refreshTokenService, never()).saveToken(any());
    }

    @Test
    void logout_foreignRefreshToken_denied() {
        AdminLogoutDTO dto = new AdminLogoutDTO("other", "refresh");
        Admin admin = Admin.builder().username("admin").password("pass").role(AdminRole.ADMIN).build();
        AdminPrincipal principal = new AdminPrincipal(admin);
        when(jwtService.extractEmail("refresh")).thenReturn("other");
        when(jwtService.extractRole("refresh")).thenReturn("ROLE_ADMIN");
        when(jwtService.isRefreshToken("refresh")).thenReturn(true);
        assertThrows(UserAccessDenied.class, () -> adminService.logout(dto, principal, null));
        verify(refreshTokenService, never()).saveToken(any());
    }

    @Test
    void logout_nonRefreshToken_denied() {
        AdminLogoutDTO dto = new AdminLogoutDTO("admin", "access");
        Admin admin = Admin.builder().username("admin").password("pass").role(AdminRole.ADMIN).build();
        AdminPrincipal principal = new AdminPrincipal(admin);
        when(jwtService.extractEmail("access")).thenReturn("admin");
        when(jwtService.extractRole("access")).thenReturn("ROLE_ADMIN");
        when(jwtService.isRefreshToken("access")).thenReturn(false);
        assertThrows(RefreshTokenNotValid.class, () -> adminService.logout(dto, principal, null));
        verify(refreshTokenService, never()).saveToken(any());
    }

    @Test
    void getAdminById_found() {
        UUID id = UUID.randomUUID();
        Admin admin = Admin.builder().adminId(id).username("admin").password("pass").role(AdminRole.ADMIN).build();
        when(adminRepository.findById(id)).thenReturn(Optional.of(admin));
        assertEquals(Optional.of(admin), adminService.getAdminById(id));
    }

    @Test
    void getAdminById_notFound() {
        UUID id = UUID.randomUUID();
        when(adminRepository.findById(id)).thenReturn(Optional.empty());
        assertEquals(Optional.empty(), adminService.getAdminById(id));
    }

    @Test
    void saveAdmin_success() {
        Admin admin = Admin.builder().adminId(UUID.randomUUID()).username("admin").password("pass").role(AdminRole.ADMIN).build();
        when(adminRepository.findByUsernameIgnoreCase("admin")).thenReturn(Optional.empty());
        when(adminRepository.save(any())).thenReturn(admin);
        Admin result = adminService.saveAdmin(admin);
        assertEquals(admin, result);
    }

    @Test
    void saveAdmin_encodesPassword() {
        Admin admin = Admin.builder().username("admin").password("PlainPass1!").role(AdminRole.ADMIN).build();
        when(adminRepository.findByUsernameIgnoreCase("admin")).thenReturn(Optional.empty());
        when(adminRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));

        Admin saved = adminService.saveAdmin(admin);

        assertNotEquals("PlainPass1!", saved.getPassword());
        assertTrue(new BCryptPasswordEncoder(12).matches("PlainPass1!", saved.getPassword()));
    }

    @Test
    void saveAdmin_usernameExists_throws() {
        Admin admin = Admin.builder().adminId(UUID.randomUUID()).username("admin").password("pass").role(AdminRole.ADMIN).build();
        when(adminRepository.findByUsernameIgnoreCase("admin")).thenReturn(Optional.of(admin));
        assertThrows(AdminUsernameAlreadyExists.class, () -> adminService.saveAdmin(admin));
    }

    @Test
    void deleteById_success() {
        UUID id = UUID.randomUUID();
        UUID currentId = UUID.randomUUID();
        when(adminRepository.existsById(id)).thenReturn(true);
        doNothing().when(adminRepository).deleteById(id);
        assertDoesNotThrow(() -> adminService.deleteById(id, currentId));
    }

    @Test
    void deleteById_notFound_throws() {
        UUID id = UUID.randomUUID();
        when(adminRepository.existsById(id)).thenReturn(false);
        assertThrows(AdminNotFound.class, () -> adminService.deleteById(id, UUID.randomUUID()));
    }

    @Test
    void deleteById_self_throws() {
        UUID id = UUID.randomUUID();
        assertThrows(UserAccessDenied.class, () -> adminService.deleteById(id, id));
        verify(adminRepository, never()).deleteById(any());
    }
}
