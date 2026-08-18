package com.example.fauna.user.service.impl;

import com.example.fauna._common.model.exception.RefreshTokenNotValid;
import com.example.fauna._common.model.dto.TokenDTO;
import com.example.fauna._common.model.exception.UserAccessDenied;
import com.example.fauna._common.service.contract.IPresenceService;
import com.example.fauna._common.service.impl.JWTService;
import com.example.fauna._common.service.impl.RefreshTokenService;
import com.example.fauna.user.model.dto.email.EmailDTO;
import com.example.fauna.user.model.dto.login.LoginUserDTO;
import com.example.fauna.user.model.dto.login.LogoutDTO;
import com.example.fauna.user.model.dto.login.UserResponseLoginDTO;
import com.example.fauna.user.model.dto.otp.OTPValidationDTO;
import com.example.fauna.user.model.dto.password.ChangePasswordDTO;
import com.example.fauna.user.model.dto.user.*;
import com.example.fauna.user.model.entity.User;
import com.example.fauna.social.repository.BlockRepository;
import com.example.fauna.cloud.service.impl.MediaService;
import com.example.fauna.user.model.exception.*;
import com.example.fauna.user.model.misc.UserPrincipal;
import com.example.fauna.user.repository.UserRepository;
import com.example.fauna.user.service.contract.IEmailService;
import com.example.fauna.user.service.contract.IUserConversionService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.*;
import org.springframework.data.domain.PageImpl;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.core.Authentication;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;

import java.time.Instant;
import java.util.*;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class UserServiceTest {
    @Mock private IUserConversionService converter;
    @Mock private UserRepository userRepository;
    @Mock private RefreshTokenService refreshTokenService;
    @Mock private BlockRepository blockRepository;
    @Mock private IEmailService emailService;
    @Mock private JWTService jwtService;
    @Mock private AuthenticationManager authenticationManager;
    @Mock private IPresenceService presenceService;
    @Mock private UserCoreCacheService userCoreCacheService;
    @Mock private UserDeletionOrchestrator userDeletionOrchestrator;
    @Mock private MediaService mediaService;

    @InjectMocks
    private UserService userService;

    @BeforeEach
    void setUp() {
        MockitoAnnotations.openMocks(this);
    }

    @Test
    void registerUser_success() {
        String plaintextPassword = "password";
        RegisterUserDTO dto = new RegisterUserDTO();
        dto.setUsername("user");
        dto.setEmail("user@test.com");
        dto.setPassword(plaintextPassword);
        User user = new User(); user.setUsername("user"); user.setEmail("user@test.com"); user.setPassword(plaintextPassword);
        when(converter.mapToUser(dto)).thenReturn(user);
        when(userRepository.existsByUsernameIncludingDeleted("user")).thenReturn(false);
        when(userRepository.existsByEmailIncludingDeleted("user@test.com")).thenReturn(false);
        when(userRepository.save(any())).thenReturn(user);
        doNothing().when(emailService).sendEmail(any());
        when(converter.mapToUserProfileDto(user)).thenReturn(new UserProfileDTO());
        UserProfileDTO result = userService.registerUser(dto);

        ArgumentCaptor<User> savedUserCaptor = ArgumentCaptor.forClass(User.class);
        verify(userRepository).save(savedUserCaptor.capture());
        String storedPassword = savedUserCaptor.getValue().getPassword();

        assertNotNull(result);
        assertNotEquals(plaintextPassword, storedPassword);
        assertTrue(new BCryptPasswordEncoder().matches(plaintextPassword, storedPassword));
    }

    @Test
    void registerUser_usernameExists_throws() {
        RegisterUserDTO dto = new RegisterUserDTO();
        dto.setUsername("user");
        User user = new User(); user.setUsername("user");
        when(converter.mapToUser(dto)).thenReturn(user);
        when(userRepository.existsByUsernameIncludingDeleted("user")).thenReturn(true);
        assertThrows(UserUsernameAlreadyExists.class, () -> userService.registerUser(dto));
    }

    @Test
    void usernameExists_returnsRepositoryResult() {
        when(userRepository.existsByUsernameIncludingDeleted("ExistingUser123")).thenReturn(true);

        assertTrue(userService.usernameExists("ExistingUser123"));
        verify(userRepository).existsByUsernameIncludingDeleted("ExistingUser123");
    }

    @Test
    void registerUser_emailExists_throws() {
        RegisterUserDTO dto = new RegisterUserDTO();
        dto.setUsername("user");
        dto.setEmail("user@test.com");
        User user = new User(); user.setUsername("user"); user.setEmail("user@test.com");
        when(converter.mapToUser(dto)).thenReturn(user);
        when(userRepository.existsByUsernameIncludingDeleted("user")).thenReturn(false);
        when(userRepository.existsByEmailIncludingDeleted("user@test.com")).thenReturn(true);
        assertThrows(EmailAlreadyExists.class, () -> userService.registerUser(dto));
    }

    @Test
    void registerUser_emailSendFails_doesNotThrow() {
        RegisterUserDTO dto = new RegisterUserDTO();
        dto.setUsername("user");
        dto.setEmail("user@test.com");
        dto.setPassword("password");
        User user = new User(); user.setUsername("user"); user.setEmail("user@test.com"); user.setPassword("password");
        when(converter.mapToUser(dto)).thenReturn(user);
        when(userRepository.existsByUsernameIncludingDeleted("user")).thenReturn(false);
        when(userRepository.existsByEmailIncludingDeleted("user@test.com")).thenReturn(false);
        when(userRepository.save(any())).thenReturn(user);
        doThrow(new RuntimeException("fail")).when(emailService).sendEmail(any());
        when(converter.mapToUserProfileDto(user)).thenReturn(new UserProfileDTO());
        assertDoesNotThrow(() -> userService.registerUser(dto));
    }

    @Test
    void login_success() {
        LoginUserDTO dto = new LoginUserDTO();
        dto.setEmail("user@test.com");
        dto.setPassword("pass");
        User user = new User(); user.setEmail("user@test.com"); user.setVerified(true); user.setBlocked(false); user.setUserId(UUID.randomUUID());
        when(userRepository.findByEmailIgnoreCase(dto.getEmail())).thenReturn(Optional.of(user));
        Authentication auth = mock(Authentication.class);
        when(authenticationManager.authenticate(any())).thenReturn(auth);
        when(auth.isAuthenticated()).thenReturn(true);
        when(jwtService.generateAccessToken(any(), any())).thenReturn("access");
        when(jwtService.generateRefreshToken(any(), any())).thenReturn("refresh");
        UserResponseLoginDTO result = userService.login(dto);
        assertEquals("Successful login", result.getMessage());
        assertEquals("access", result.getTokenDTO().getAccessToken());
        assertEquals("refresh", result.getTokenDTO().getRefreshToken());
        assertEquals(user.getUserId(), result.getUserId());
    }

    @Test
    void login_wrongEmail_throws() {
        LoginUserDTO dto = new LoginUserDTO();
        dto.setEmail("notfound@test.com");
        when(userRepository.findByEmailIgnoreCase(dto.getEmail())).thenReturn(Optional.empty());
        assertThrows(InvalidUserCredentials.class, () -> userService.login(dto));
    }

    @Test
    void login_wrongPassword_throws() {
        LoginUserDTO dto = new LoginUserDTO();
        dto.setEmail("user@test.com");
        dto.setPassword("wrong");
        User user = new User(); user.setEmail("user@test.com"); user.setVerified(true); user.setBlocked(false);
        when(userRepository.findByEmailIgnoreCase(dto.getEmail())).thenReturn(Optional.of(user));
        Authentication auth = mock(Authentication.class);
        when(authenticationManager.authenticate(any())).thenReturn(auth);
        when(auth.isAuthenticated()).thenReturn(false);
        assertThrows(InvalidUserCredentials.class, () -> userService.login(dto));
    }

    @Test
    void login_notVerified_throws() {
        LoginUserDTO dto = new LoginUserDTO();
        dto.setEmail("user@test.com");
        dto.setPassword("pass");
        User user = new User(); user.setEmail("user@test.com"); user.setVerified(false); user.setBlocked(false);
        when(userRepository.findByEmailIgnoreCase(dto.getEmail())).thenReturn(Optional.of(user));
        Authentication auth = mock(Authentication.class);
        when(authenticationManager.authenticate(any())).thenReturn(auth);
        when(auth.isAuthenticated()).thenReturn(true);
        assertThrows(UserNotVerified.class, () -> userService.login(dto));
    }

    @Test
    void login_blocked_throws() {
        LoginUserDTO dto = new LoginUserDTO();
        dto.setEmail("user@test.com");
        dto.setPassword("pass");
        User user = new User(); user.setEmail("user@test.com"); user.setVerified(true); user.setBlocked(true);
        when(userRepository.findByEmailIgnoreCase(dto.getEmail())).thenReturn(Optional.of(user));
        Authentication auth = mock(Authentication.class);
        when(authenticationManager.authenticate(any())).thenReturn(auth);
        when(auth.isAuthenticated()).thenReturn(true);
        assertThrows(UserIsSystematicallyBlocked.class, () -> userService.login(dto));
    }

    @Test
    void refreshToken_success() {
        String refreshToken = "refresh";
        User user = new User(); user.setEmail("user@test.com"); user.setBlocked(false);
        when(jwtService.isRefreshToken(refreshToken)).thenReturn(true);
        when(refreshTokenService.isTokenRevoked(refreshToken)).thenReturn(false);
        when(jwtService.extractEmail(refreshToken)).thenReturn("user@test.com");
        when(jwtService.extractRole(refreshToken)).thenReturn("ROLE_USER");
        when(jwtService.isTokenExpired(refreshToken)).thenReturn(false);
        when(userRepository.findByEmailIgnoreCase("user@test.com")).thenReturn(Optional.of(user));
        when(jwtService.generateAccessToken(any(), any())).thenReturn("newAccess");
        TokenDTO result = userService.refreshToken(refreshToken);
        assertEquals("newAccess", result.getAccessToken());
        assertEquals(refreshToken, result.getRefreshToken());
    }

    @Test
    void refreshToken_null_throws() {
        assertThrows(RefreshTokenNotValid.class, () -> userService.refreshToken(null));
    }

    @Test
    void refreshToken_accessToken_throws() {
        when(jwtService.isRefreshToken("access")).thenReturn(false);
        assertThrows(RefreshTokenNotValid.class, () -> userService.refreshToken("access"));
    }

    @Test
    void refreshToken_revoked_throws() {
        when(jwtService.isRefreshToken("refresh")).thenReturn(true);
        when(refreshTokenService.isTokenRevoked("refresh")).thenReturn(true);
        assertThrows(RefreshTokenNotValid.class, () -> userService.refreshToken("refresh"));
    }

    @Test
    void refreshToken_expired_throws() {
        when(jwtService.isRefreshToken("refresh")).thenReturn(true);
        when(refreshTokenService.isTokenRevoked("refresh")).thenReturn(false);
        when(jwtService.extractEmail("refresh")).thenReturn("user@test.com");
        when(jwtService.extractRole("refresh")).thenReturn("ROLE_USER");
        when(jwtService.isTokenExpired("refresh")).thenReturn(true);
        assertThrows(RefreshTokenNotValid.class, () -> userService.refreshToken("refresh"));
    }

    @Test
    void refreshToken_blocked_throws() {
        when(jwtService.isRefreshToken("refresh")).thenReturn(true);
        when(refreshTokenService.isTokenRevoked("refresh")).thenReturn(false);
        when(jwtService.extractEmail("refresh")).thenReturn("user@test.com");
        when(jwtService.extractRole("refresh")).thenReturn("ROLE_USER");
        when(jwtService.isTokenExpired("refresh")).thenReturn(false);
        User user = new User(); user.setBlocked(true);
        when(userRepository.findByEmailIgnoreCase("user@test.com")).thenReturn(Optional.of(user));
        assertThrows(UserIsSystematicallyBlocked.class, () -> userService.refreshToken("refresh"));
    }

    @Test
    void sendVerificationCode_success() {
        User user = new User(); user.setEmail("user@test.com"); user.setUsername("user"); user.setVerified(false); user.setBlocked(false);
        when(userRepository.findByEmailIgnoreCase("user@test.com")).thenReturn(Optional.of(user));
        doNothing().when(emailService).sendEmail(any());
        when(userRepository.save(any())).thenReturn(user);
        assertDoesNotThrow(() -> userService.sendVerificationCode("user@test.com"));
    }

    @Test
    void sendVerificationCode_alreadyVerified_throws() {
        User user = new User(); user.setEmail("user@test.com"); user.setVerified(true);
        when(userRepository.findByEmailIgnoreCase("user@test.com")).thenReturn(Optional.of(user));
        assertThrows(UserAlreadyVerified.class, () -> userService.sendVerificationCode("user@test.com"));
    }

    @Test
    void sendVerificationCode_blocked_throws() {
        User user = new User(); user.setEmail("user@test.com"); user.setVerified(false); user.setBlocked(true);
        when(userRepository.findByEmailIgnoreCase("user@test.com")).thenReturn(Optional.of(user));
        assertThrows(UserIsSystematicallyBlocked.class, () -> userService.sendVerificationCode("user@test.com"));
    }

    @Test
    void verifyCode_success() {
        OTPValidationDTO dto = new OTPValidationDTO();
        dto.setEmail("user@test.com");
        dto.setOtp("780023");
        User user = new User(); user.setEmail("user@test.com"); user.setVerified(false); user.setVerificationCode("780023"); user.setExpirationTime(Instant.now().plusSeconds(10));
        when(userRepository.findByEmailIgnoreCase("user@test.com")).thenReturn(Optional.of(user));
        when(userRepository.save(any())).thenReturn(user);
        assertDoesNotThrow(() -> userService.verifyCode(dto));
    }

    @Test
    void verifyCode_blocked_throws() {
        OTPValidationDTO dto = new OTPValidationDTO();
        dto.setEmail("user@test.com");
        dto.setOtp("780023");
        User user = new User(); user.setEmail("user@test.com"); user.setBlocked(true); user.setVerified(false);
        when(userRepository.findByEmailIgnoreCase("user@test.com")).thenReturn(Optional.of(user));
        assertThrows(UserIsSystematicallyBlocked.class, () -> userService.verifyCode(dto));
    }

    @Test
    void verifyCode_alreadyVerified_throws() {
        OTPValidationDTO dto = new OTPValidationDTO();
        dto.setEmail("user@test.com");
        dto.setOtp("780023");
        User user = new User(); user.setEmail("user@test.com"); user.setVerified(true);
        when(userRepository.findByEmailIgnoreCase("user@test.com")).thenReturn(Optional.of(user));
        assertThrows(UserAlreadyVerified.class, () -> userService.verifyCode(dto));
    }

    @Test
    void verifyCode_wrongOtp_throws() {
        OTPValidationDTO dto = new OTPValidationDTO();
        dto.setEmail("user@test.com");
        dto.setOtp("000000");
        User user = new User(); user.setEmail("user@test.com"); user.setVerified(false); user.setVerificationCode("780023");
        when(userRepository.findByEmailIgnoreCase("user@test.com")).thenReturn(Optional.of(user));
        assertThrows(InvalidOTPCode.class, () -> userService.verifyCode(dto));
    }

    @Test
    void verifyCode_expiredOtp_throws() {
        OTPValidationDTO dto = new OTPValidationDTO();
        dto.setEmail("user@test.com");
        dto.setOtp("780023");
        User user = new User(); user.setEmail("user@test.com"); user.setVerified(false); user.setVerificationCode("780023"); user.setExpirationTime(Instant.now().minusSeconds(10));
        when(userRepository.findByEmailIgnoreCase("user@test.com")).thenReturn(Optional.of(user));
        assertThrows(ExpiredOTP.class, () -> userService.verifyCode(dto));
    }

    @Test
    void sendResetPasswordOTP_success() {
        EmailDTO dto = new EmailDTO();
        dto.setEmail("user@test.com");
        User user = new User(); user.setEmail("user@test.com"); user.setUsername("user"); user.setBlocked(false);
        when(userRepository.findByEmailIgnoreCase("user@test.com")).thenReturn(Optional.of(user));
        doNothing().when(emailService).sendEmail(any());
        when(userRepository.save(any())).thenReturn(user);
        assertDoesNotThrow(() -> userService.sendResetPasswordOTP(dto));
    }

    @Test
    void sendResetPasswordOTP_blocked_throws() {
        EmailDTO dto = new EmailDTO();
        dto.setEmail("user@test.com");
        User user = new User(); user.setEmail("user@test.com"); user.setBlocked(true);
        when(userRepository.findByEmailIgnoreCase("user@test.com")).thenReturn(Optional.of(user));
        assertThrows(UserIsSystematicallyBlocked.class, () -> userService.sendResetPasswordOTP(dto));
    }

    @Test
    void verifyResetOTP_success() {
        User user = new User(); user.setEmail("user@test.com"); user.setResetCode("607234"); user.setResetCodeExpirationTime(Instant.now().plusSeconds(10));
        when(userRepository.findByEmailIgnoreCase("user@test.com")).thenReturn(Optional.of(user));
        assertDoesNotThrow(() -> userService.verifyResetOTP("user@test.com", "607234"));
    }

    @Test
    void verifyResetOTP_wrongOtp_throws() {
        User user = new User(); user.setEmail("user@test.com"); user.setResetCode("607234");
        when(userRepository.findByEmailIgnoreCase("user@test.com")).thenReturn(Optional.of(user));
        assertThrows(InvalidOTPCode.class, () -> userService.verifyResetOTP("user@test.com", "000000"));
    }

    @Test
    void verifyResetOTP_expired_throws() {
        User user = new User(); user.setEmail("user@test.com"); user.setResetCode("607234"); user.setResetCodeExpirationTime(Instant.now().minusSeconds(10));
        when(userRepository.findByEmailIgnoreCase("user@test.com")).thenReturn(Optional.of(user));
        assertThrows(ExpiredOTP.class, () -> userService.verifyResetOTP("user@test.com", "607234"));
    }

    @Test
    void resetPassword_success() {
        String newPassword = "password";
        User user = new User(); user.setEmail("user@test.com"); user.setResetCode("607234");
        user.setResetCodeExpirationTime(Instant.now().plusSeconds(60));
        when(userRepository.findByEmailIgnoreCase("user@test.com")).thenReturn(Optional.of(user));
        when(userRepository.save(any())).thenReturn(user);

        assertDoesNotThrow(() -> userService.resetPassword("user@test.com", "607234", newPassword));

        ArgumentCaptor<User> savedUserCaptor = ArgumentCaptor.forClass(User.class);
        verify(userRepository).save(savedUserCaptor.capture());
        User savedUser = savedUserCaptor.getValue();

        assertNotEquals(newPassword, savedUser.getPassword());
        assertTrue(new BCryptPasswordEncoder().matches(newPassword, savedUser.getPassword()));
        assertNull(savedUser.getResetCode());
        assertNull(savedUser.getResetCodeExpirationTime());
    }

    @Test
    void resetPassword_blocked_throws() {
        User user = new User(); user.setEmail("user@test.com"); user.setBlocked(true); user.setResetCode("607234");
        when(userRepository.findByEmailIgnoreCase("user@test.com")).thenReturn(Optional.of(user));
        assertThrows(UserIsSystematicallyBlocked.class,
                () -> userService.resetPassword("user@test.com", "607234", "newPass123!"));
        verify(userRepository, never()).save(any());
    }

    @Test
    void resetPassword_wrongOtp_throws() {
        User user = new User(); user.setEmail("user@test.com"); user.setResetCode("607234");
        when(userRepository.findByEmailIgnoreCase("user@test.com")).thenReturn(Optional.of(user));
        assertThrows(InvalidOTPCode.class, () -> userService.resetPassword("user@test.com", "000000", "newPass123!"));
    }

    @Test
    void resetPassword_expiredOtp_throws() {
        User user = new User(); user.setEmail("user@test.com"); user.setResetCode("607234");
        user.setResetCodeExpirationTime(Instant.now().minusSeconds(10));
        when(userRepository.findByEmailIgnoreCase("user@test.com")).thenReturn(Optional.of(user));
        assertThrows(ExpiredOTP.class, () -> userService.resetPassword("user@test.com", "607234", "newPass123!"));
        verify(userRepository, never()).save(any());
    }

    @Test
    void resetPassword_nullExpiration_throws() {
        User user = new User(); user.setEmail("user@test.com"); user.setResetCode("607234");
        when(userRepository.findByEmailIgnoreCase("user@test.com")).thenReturn(Optional.of(user));
        assertThrows(ExpiredOTP.class, () -> userService.resetPassword("user@test.com", "607234", "newPass123!"));
        verify(userRepository, never()).save(any());
    }

    @Test
    void sendVerificationCode_generatesRandomSixDigitCode() {
        User user = new User(); user.setEmail("user@test.com"); user.setVerified(false); user.setBlocked(false);
        when(userRepository.findByEmailIgnoreCase("user@test.com")).thenReturn(Optional.of(user));
        userService.sendVerificationCode("user@test.com");
        assertNotNull(user.getVerificationCode());
        assertTrue(user.getVerificationCode().matches("\\d{6}"), "OTP must be a 6-digit code");
        assertNotEquals("780023", user.getVerificationCode(), "OTP must not be the old hardcoded value");
    }

    @Test
    void sendResetPasswordOTP_generatesRandomSixDigitCode() {
        EmailDTO dto = new EmailDTO(); dto.setEmail("user@test.com");
        User user = new User(); user.setEmail("user@test.com"); user.setBlocked(false);
        when(userRepository.findByEmailIgnoreCase("user@test.com")).thenReturn(Optional.of(user));
        userService.sendResetPasswordOTP(dto);
        assertNotNull(user.getResetCode());
        assertTrue(user.getResetCode().matches("\\d{6}"), "OTP must be a 6-digit code");
        assertNotEquals("607234", user.getResetCode(), "OTP must not be the old hardcoded value");
    }

    @Test
    void blockUser_success() {
        SystemBlockUserDTO dto = new SystemBlockUserDTO();
        dto.setEmail("user@test.com");
        User user = new User(); user.setEmail("user@test.com"); user.setBlocked(false);
        when(userRepository.findByEmailIgnoreCase("user@test.com")).thenReturn(Optional.of(user));
        doNothing().when(emailService).sendEmail(any());
        assertDoesNotThrow(() -> userService.blockUser(dto));
        assertTrue(user.isBlocked());
    }

    @Test
    void blockUser_alreadyBlocked_throws() {
        SystemBlockUserDTO dto = new SystemBlockUserDTO();
        dto.setEmail("user@test.com");
        User user = new User(); user.setEmail("user@test.com"); user.setBlocked(true);
        when(userRepository.findByEmailIgnoreCase("user@test.com")).thenReturn(Optional.of(user));
        assertThrows(UserAlreadySystematicallyBlocked.class, () -> userService.blockUser(dto));
    }

    @Test
    void unblockUser_success() {
        SystemBlockUserDTO dto = new SystemBlockUserDTO();
        dto.setEmail("user@test.com");
        User user = new User(); user.setEmail("user@test.com"); user.setBlocked(true);
        when(userRepository.findByEmailIgnoreCase("user@test.com")).thenReturn(Optional.of(user));
        assertDoesNotThrow(() -> userService.unblockUser(dto));
        assertFalse(user.isBlocked());
    }

    @Test
    void unblockUser_alreadyUnblocked_throws() {
        SystemBlockUserDTO dto = new SystemBlockUserDTO();
        dto.setEmail("user@test.com");
        User user = new User(); user.setEmail("user@test.com"); user.setBlocked(false);
        when(userRepository.findByEmailIgnoreCase("user@test.com")).thenReturn(Optional.of(user));
        assertThrows(UserAlreadySystematicallyUnblocked.class, () -> userService.unblockUser(dto));
    }

    @Test
    void changePassword_success() {
        String currentPassword = "password";
        String newPassword = "newwords";
        BCryptPasswordEncoder passwordEncoder = new BCryptPasswordEncoder(12);
        ChangePasswordDTO dto = new ChangePasswordDTO();
        dto.setEmail("user@test.com");
        dto.setCurrentPassword(currentPassword);
        dto.setNewPassword(newPassword);
        User user = new User();
        user.setEmail("user@test.com");
        user.setPassword(passwordEncoder.encode(currentPassword));
        when(userRepository.findByEmailIgnoreCase("user@test.com")).thenReturn(Optional.of(user));
        when(userRepository.save(any())).thenReturn(user);

        assertDoesNotThrow(() -> userService.changePassword(dto));

        ArgumentCaptor<User> savedUserCaptor = ArgumentCaptor.forClass(User.class);
        verify(userRepository).save(savedUserCaptor.capture());
        String storedPassword = savedUserCaptor.getValue().getPassword();

        assertNotEquals(newPassword, storedPassword);
        assertTrue(passwordEncoder.matches(newPassword, storedPassword));
        assertFalse(passwordEncoder.matches(currentPassword, storedPassword));
    }

    @Test
    void changePassword_wrongCurrentPassword_throws() {
        ChangePasswordDTO dto = new ChangePasswordDTO();
        dto.setEmail("user@test.com");
        dto.setCurrentPassword("WrongPass1!");
        dto.setNewPassword("NewPass123!");
        User user = new User();
        user.setEmail("user@test.com");
        user.setPassword(new org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder(12).encode("OldPass123!"));
        when(userRepository.findByEmailIgnoreCase("user@test.com")).thenReturn(Optional.of(user));
        assertThrows(InvalidUserCredentials.class, () -> userService.changePassword(dto));
        verify(userRepository, never()).save(any());
    }

    @Test
    void changePassword_userNotFound_throws() {
        ChangePasswordDTO dto = new ChangePasswordDTO();
        dto.setEmail("notfound@test.com");
        dto.setCurrentPassword("OldPass123!");
        dto.setNewPassword("NewPass123!");
        when(userRepository.findByEmailIgnoreCase("notfound@test.com")).thenReturn(Optional.empty());
        assertThrows(UserNotFound.class, () -> userService.changePassword(dto));
    }

    @Test
    void deleteUser_success() {
        EmailDTO dto = new EmailDTO();
        dto.setEmail("user@test.com");
        UUID userId = UUID.randomUUID();
        User user = new User();
        user.setUserId(userId);
        user.setEmail("user@test.com");
        when(userRepository.findByEmailIgnoreCase("user@test.com")).thenReturn(Optional.of(user));
        doNothing().when(emailService).sendEmail(any());
        doNothing().when(userRepository).deleteByEmail("user@test.com");
        assertDoesNotThrow(() -> userService.deleteUser(dto));
        verify(userDeletionOrchestrator).softDeleteUserData(userId);
    }

    @Test
    void deleteUser_notFound_throws() {
        EmailDTO dto = new EmailDTO();
        dto.setEmail("notfound@test.com");
        when(userRepository.findByEmailIgnoreCase("notfound@test.com")).thenReturn(Optional.empty());
        assertThrows(UserNotFound.class, () -> userService.deleteUser(dto));
    }

    @Test
    void logout_success() {
        LogoutDTO dto = new LogoutDTO("refresh");
        User user = new User();
        user.setEmail("user@test.com");
        user.setUserId(UUID.randomUUID());
        when(refreshTokenService.isTokenRevoked("refresh")).thenReturn(false);
        when(jwtService.isRefreshToken("refresh")).thenReturn(true);
        when(jwtService.extractEmail("refresh")).thenReturn("user@test.com");
        when(refreshTokenService.saveToken("refresh")).thenReturn(true);
        assertDoesNotThrow(() -> userService.logout(dto, new UserPrincipal(user), null));
        verify(presenceService).clear(user.getUserId());
        verifyNoInteractions(userRepository);
    }

    @Test
    void logout_alreadyLoggedOut_throws() {
        LogoutDTO dto = new LogoutDTO("refresh");
        User user = new User(); user.setEmail("user@test.com");
        when(refreshTokenService.isTokenRevoked("refresh")).thenReturn(true);
        assertThrows(UserAlreadyLoggedOut.class,
                () -> userService.logout(dto, new UserPrincipal(user), null));
    }

    @Test
    void logout_alsoRevokesAccessToken() {
        LogoutDTO dto = new LogoutDTO("refresh");
        User user = new User();
        user.setEmail("user@test.com");
        user.setUserId(UUID.randomUUID());
        when(refreshTokenService.isTokenRevoked("refresh")).thenReturn(false);
        when(refreshTokenService.isTokenRevoked("access")).thenReturn(false);
        when(jwtService.isRefreshToken("refresh")).thenReturn(true);
        when(jwtService.extractEmail("refresh")).thenReturn("user@test.com");
        when(jwtService.isAccessToken("access")).thenReturn(true);
        when(refreshTokenService.saveToken(anyString())).thenReturn(true);
        assertDoesNotThrow(() -> userService.logout(dto, new UserPrincipal(user), "access"));
        verify(refreshTokenService).saveToken("refresh");
        verify(refreshTokenService).saveToken("access");
    }

    @Test
    void logout_foreignRefreshToken_denied() {
        LogoutDTO dto = new LogoutDTO("refresh");
        User user = new User();
        user.setEmail("user@test.com");
        when(refreshTokenService.isTokenRevoked("refresh")).thenReturn(false);
        when(jwtService.isRefreshToken("refresh")).thenReturn(true);
        when(jwtService.extractEmail("refresh")).thenReturn("other@test.com");
        assertThrows(UserAccessDenied.class,
                () -> userService.logout(dto, new UserPrincipal(user), null));
        verify(refreshTokenService, never()).saveToken(any());
    }

    @Test
    void logout_nonRefreshToken_denied() {
        LogoutDTO dto = new LogoutDTO("access-looking");
        User user = new User();
        user.setEmail("user@test.com");
        when(refreshTokenService.isTokenRevoked("access-looking")).thenReturn(false);
        when(jwtService.isRefreshToken("access-looking")).thenReturn(false);
        assertThrows(RefreshTokenNotValid.class,
                () -> userService.logout(dto, new UserPrincipal(user), null));
        verify(refreshTokenService, never()).saveToken(any());
    }

    @Test
    void updateUserById_success() {
        UUID userId = UUID.randomUUID();
        UpdateUserProfileDTO dto = new UpdateUserProfileDTO();
        dto.setName("New Name");
        dto.setBio("New Bio");
        UUID mediaId = UUID.randomUUID();
        dto.setProfilePictureMediaId(mediaId);
        User user = new User(); user.setUserId(userId);
        when(userRepository.existsById(userId)).thenReturn(true);
        when(userRepository.findById(userId)).thenReturn(Optional.of(user));
        when(userRepository.save(any())).thenReturn(user);
        doNothing().when(mediaService).assertMediaForPurpose(any(), any(), any());
        doNothing().when(mediaService).cleanupRemovedMedia(any(), any(), any());
        when(converter.mapToUserProfileDto(any(User.class))).thenReturn(new UserProfileDTO());
        assertNotNull(userService.updateUserById(userId, dto));
    }

    @Test
    void updateUserById_notFound_throws() {
        UUID userId = UUID.randomUUID();
        UpdateUserProfileDTO dto = new UpdateUserProfileDTO();
        when(userRepository.existsById(userId)).thenReturn(false);
        assertThrows(UserNotFound.class, () -> userService.updateUserById(userId, dto));
    }

    @Test
    void getUserById_success() {
        UUID requesterId = UUID.randomUUID();
        UUID userId = UUID.randomUUID();
        UserCoreCacheDTO core = new UserCoreCacheDTO();
        when(blockRepository.existsByBlockerIdAndBlockedId(requesterId, userId)).thenReturn(false);
        when(blockRepository.existsByBlockerIdAndBlockedId(userId, requesterId)).thenReturn(false);
        when(userCoreCacheService.get(userId)).thenReturn(core);
        when(converter.mapToUserProfileDto(core)).thenReturn(new UserProfileDTO());
        assertNotNull(userService.getUserById(requesterId, userId));
    }

    @Test
    void getUserById_blocked_throws() {
        UUID requesterId = UUID.randomUUID();
        UUID userId = UUID.randomUUID();
        when(blockRepository.existsByBlockerIdAndBlockedId(requesterId, userId)).thenReturn(true);
        assertThrows(UserAccessDenied.class, () -> userService.getUserById(requesterId, userId));
    }

    @Test
    void getUsersByPrefixUsername_success() {
        UUID requesterId = UUID.randomUUID();
        List<User> users = List.of(new User());
        when(userRepository.findByUsernameStartingWithIgnoreCaseExcludingBlocked(eq("pre"), eq(requesterId), any())).thenReturn(new PageImpl<>(users));
        when(converter.mapToUserProfileDto(any(User.class))).thenReturn(new UserProfileDTO());
        assertNotNull(userService.getUsersByPrefixUsername(requesterId, 0, 10, "username", "asc", "pre"));
    }

    @Test
    void getProfilePictureURLByUserId_success() {
        UUID requesterId = UUID.randomUUID();
        UUID userId = UUID.randomUUID();
        UserCoreCacheDTO core = new UserCoreCacheDTO();
        UUID profileMediaId = UUID.randomUUID();
        core.setProfilePictureMediaId(profileMediaId);
        when(blockRepository.existsByBlockerIdAndBlockedId(requesterId, userId)).thenReturn(false);
        when(blockRepository.existsByBlockerIdAndBlockedId(userId, requesterId)).thenReturn(false);
        when(userCoreCacheService.get(userId)).thenReturn(core);
        when(mediaService.resolveUrl(profileMediaId)).thenReturn("http://pic.url");
        assertEquals("http://pic.url", userService.getProfilePictureURLByUserId(requesterId, userId).getProfilePictureURL());
    }

    @Test
    void getProfilePictureURLByUserId_blocked_throws() {
        UUID requesterId = UUID.randomUUID();
        UUID userId = UUID.randomUUID();
        when(blockRepository.existsByBlockerIdAndBlockedId(requesterId, userId)).thenReturn(true);
        assertThrows(UserAccessDenied.class, () -> userService.getProfilePictureURLByUserId(requesterId, userId));
    }

    @Test
    void userExistsById_true() {
        UUID userId = UUID.randomUUID();
        when(userRepository.findById(userId)).thenReturn(Optional.of(new User()));
        assertTrue(userService.userExistsById(userId));
    }

    @Test
    void userExistsById_false() {
        UUID userId = UUID.randomUUID();
        when(userRepository.findById(userId)).thenReturn(Optional.empty());
        assertFalse(userService.userExistsById(userId));
    }
}
