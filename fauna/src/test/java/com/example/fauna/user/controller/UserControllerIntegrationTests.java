package com.example.fauna.user.controller;

import com.example.fauna.social.repository.BlockRepository;
import com.example.fauna.support.IntegrationTestBase;
import com.example.fauna.support.TestDataUtil;
import com.example.fauna.user.model.dto.email.EmailDTO;
import com.example.fauna.user.model.dto.email.EmailRequestDTO;
import com.example.fauna.user.model.dto.login.LoginUserDTO;
import com.example.fauna.user.model.dto.login.LogoutDTO;
import com.example.fauna.user.model.dto.otp.OTPValidationDTO;
import com.example.fauna.user.model.dto.password.ChangePasswordDTO;
import com.example.fauna.user.model.dto.password.ResetPasswordDTO;
import com.example.fauna.user.model.dto.user.RegisterUserDTO;
import com.example.fauna.user.model.dto.user.SystemBlockUserDTO;
import com.example.fauna.user.model.dto.user.UpdateUserProfileDTO;
import com.example.fauna.user.model.entity.User;
import com.example.fauna.user.model.misc.UserPrincipal;
import com.example.fauna.user.repository.UserRepository;
import com.example.fauna.user.service.contract.IUserService;
import com.fasterxml.jackson.databind.JsonNode;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.test.web.servlet.MvcResult;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.UUID;
import java.util.stream.Stream;

import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.hasSize;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * HTTP-layer tests for {@link UserController}. Follows the current integration pattern:
 * security filters are disabled and the authenticated principal is injected directly into
 * the {@link SecurityContextHolder} via {@link UserPrincipal}.
 */
@AutoConfigureMockMvc(addFilters = false)
public class UserControllerIntegrationTests extends IntegrationTestBase {

    private static final BCryptPasswordEncoder PASSWORD_ENCODER = new BCryptPasswordEncoder();
    private static final String PASSWORD_REQUIRED_MESSAGE = "Password is required.";
    private static final String PASSWORD_LENGTH_MESSAGE = "Password must be between 8 and 32 characters.";

    private static Stream<String> validSimplifiedPasswords() {
        return Stream.of("password", "PASSWORD", "12345678", "!!!!!!!!", "x".repeat(32));
    }

    private static String validationError(String field, String message) {
        return "$.message[?(@.field == '" + field + "' && @.message == '" + message + "')]";
    }

    @Autowired private IUserService userService;
    @Autowired private UserRepository userRepository;
    @Autowired private BlockRepository blockRepository;

    private User createUser(String username) {
        return userService.saveUser(TestDataUtil.createTestUser(username));
    }

    private void authAs(User user) {
        UserPrincipal principal = new UserPrincipal(user);
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(principal, null, principal.getAuthorities()));
    }

    /** Simulates a caller that is authenticated but is not a regular user (e.g. an admin). */
    private void authAsNonUser() {
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken("admin", null));
    }

    private String obtainRefreshToken(String email, String password) throws Exception {
        LoginUserDTO login = new LoginUserDTO();
        login.setEmail(email);
        login.setPassword(password);
        MvcResult result = mockMvc.perform(post("/api/user/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(login)))
                .andExpect(status().isOk())
                .andReturn();
        JsonNode json = objectMapper.readTree(result.getResponse().getContentAsString());
        return json.get("tokenDTO").get("refreshToken").asText();
    }

    private void assertLoginRejected(String email, String password) throws Exception {
        LoginUserDTO login = new LoginUserDTO();
        login.setEmail(email);
        login.setPassword(password);

        mockMvc.perform(post("/api/user/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(login)))
                .andExpect(status().isBadRequest());
    }

    @Test
    void getSuggestedUsers_whenEmpty_returnsOkWithEmptyPage() throws Exception {
        User user = createUser("suggestedEmptyUser");
        authAs(user);

        mockMvc.perform(get("/api/user/auth/suggested"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content", hasSize(0)))
                .andExpect(jsonPath("$.totalElements").value(0));
    }

    // ---------- signup ----------

    @ParameterizedTest
    @MethodSource("validSimplifiedPasswords")
    void signup_validSimplifiedPassword_returnsCreatedAndStoresHash(String password) throws Exception {
        RegisterUserDTO dto = new RegisterUserDTO();
        dto.setUsername("newuser");
        dto.setEmail("newuser@example.com");
        dto.setPassword(password);

        mockMvc.perform(post("/api/user/auth/signup")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(dto)))
                .andExpect(status().isCreated());

        User savedUser = userRepository.findByEmailIgnoreCase(dto.getEmail()).orElseThrow();
        assertNotEquals(dto.getPassword(), savedUser.getPassword());
        assertTrue(PASSWORD_ENCODER.matches(dto.getPassword(), savedUser.getPassword()));
        verify(emailService).sendEmail(any(EmailRequestDTO.class));
    }

    @Test
    void signup_sevenCharacterPassword_returnsNotAcceptableWithoutCreatingUser() throws Exception {
        RegisterUserDTO dto = new RegisterUserDTO();
        dto.setUsername("newuser");
        dto.setEmail("newuser@example.com");
        dto.setPassword("1234567");

        mockMvc.perform(post("/api/user/auth/signup")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(dto)))
                .andExpect(status().isNotAcceptable())
                .andExpect(jsonPath(
                        validationError("password", PASSWORD_LENGTH_MESSAGE),
                        hasSize(1)
                ));

        assertTrue(userRepository.findByEmailIgnoreCase(dto.getEmail()).isEmpty());
        verify(emailService, never()).sendEmail(any(EmailRequestDTO.class));
    }

    @Test
    void signup_invalidEmail_returnsNotAcceptable() throws Exception {
        RegisterUserDTO dto = new RegisterUserDTO();
        dto.setUsername("newuser");
        dto.setEmail("newuserexample.com");
        dto.setPassword("Test123#");

        mockMvc.perform(post("/api/user/auth/signup")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(dto)))
                .andExpect(status().isNotAcceptable());
    }

    @Test
    void signup_invalidUsername_returnsNotAcceptable() throws Exception {
        RegisterUserDTO dto = new RegisterUserDTO();
        dto.setUsername("usr");
        dto.setEmail("newuser@example.com");
        dto.setPassword("Test123#");

        mockMvc.perform(post("/api/user/auth/signup")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(dto)))
                .andExpect(status().isNotAcceptable());
    }

    @Test
    void signup_usernameWithNonAlphanumericCharacters_returnsNotAcceptable() throws Exception {
        RegisterUserDTO dto = new RegisterUserDTO();
        dto.setUsername("example@gmail.com");
        dto.setEmail("newuser@example.com");
        dto.setPassword("Test123#");

        mockMvc.perform(post("/api/user/auth/signup")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(dto)))
                .andExpect(status().isNotAcceptable())
                .andExpect(jsonPath("$.message[*].field", hasItem("username")))
                .andExpect(jsonPath("$.message[*].message",
                        hasItem("Username can only contain letters and numbers.")));
    }

    @Test
    void usernameExists_returnsCaseInsensitiveResult() throws Exception {
        mockMvc.perform(get("/api/user/auth/username-exists")
                        .param("username", "Available123"))
                .andExpect(status().isOk())
                .andExpect(content().string("false"));

        createUser("ExistingUser123");

        mockMvc.perform(get("/api/user/auth/username-exists")
                        .param("username", "existinguser123"))
                .andExpect(status().isOk())
                .andExpect(content().string("true"));
    }

    // ---------- login ----------

    @Test
    void login_validCredentials_returnsOk() throws Exception {
        User user = createUser("userA");
        LoginUserDTO dto = new LoginUserDTO();
        dto.setEmail(user.getEmail());
        dto.setPassword(DEFAULT_PASSWORD);

        mockMvc.perform(post("/api/user/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(dto)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.tokenDTO.accessToken").exists())
                .andExpect(jsonPath("$.userId").value(user.getUserId().toString()));
    }

    @Test
    void login_invalidEmail_returnsUnauthorized() throws Exception {
        createUser("userA");
        LoginUserDTO dto = new LoginUserDTO();
        dto.setEmail("nobody@example.com");
        dto.setPassword(DEFAULT_PASSWORD);

        mockMvc.perform(post("/api/user/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(dto)))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void login_wrongPassword_returnsBadRequest() throws Exception {
        User user = createUser("userA");
        LoginUserDTO dto = new LoginUserDTO();
        dto.setEmail(user.getEmail());
        dto.setPassword("Wrong123#");

        mockMvc.perform(post("/api/user/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(dto)))
                .andExpect(status().isBadRequest());
    }

    @Test
    void login_blockedUser_returnsForbidden() throws Exception {
        User user = createUser("userA");
        user.setBlocked(true);
        userRepository.save(user);

        LoginUserDTO dto = new LoginUserDTO();
        dto.setEmail(user.getEmail());
        dto.setPassword(DEFAULT_PASSWORD);

        mockMvc.perform(post("/api/user/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(dto)))
                .andExpect(status().isForbidden());
    }

    // ---------- registration OTP ----------

    @Test
    void verifyRegisterOtp_success() throws Exception {
        User user = createUser("userA");
        user.setVerified(false);
        user.setVerificationCode("123456");
        user.setExpirationTime(Instant.now().plus(10, ChronoUnit.MINUTES));
        userRepository.save(user);

        OTPValidationDTO dto = new OTPValidationDTO();
        dto.setEmail(user.getEmail());
        dto.setOtp("123456");

        mockMvc.perform(put("/api/user/auth/verify")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(dto)))
                .andExpect(status().isOk());
    }

    @Test
    void verifyRegisterOtp_alreadyVerified_returnsConflict() throws Exception {
        User user = createUser("userA");
        user.setVerified(true);
        user.setVerificationCode("123456");
        userRepository.save(user);

        OTPValidationDTO dto = new OTPValidationDTO();
        dto.setEmail(user.getEmail());
        dto.setOtp("123456");

        mockMvc.perform(put("/api/user/auth/verify")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(dto)))
                .andExpect(status().isConflict());
    }

    @Test
    void verifyRegisterOtp_invalidCode_returnsBadRequest() throws Exception {
        User user = createUser("userA");
        user.setVerified(false);
        user.setVerificationCode("123456");
        user.setExpirationTime(Instant.now().plus(10, ChronoUnit.MINUTES));
        userRepository.save(user);

        OTPValidationDTO dto = new OTPValidationDTO();
        dto.setEmail(user.getEmail());
        dto.setOtp("654321");

        mockMvc.perform(put("/api/user/auth/verify")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(dto)))
                .andExpect(status().isBadRequest());
    }

    // ---------- reset password ----------

    @Test
    void sendResetOtp_success() throws Exception {
        User user = createUser("userA");
        EmailDTO dto = new EmailDTO();
        dto.setEmail(user.getEmail());

        mockMvc.perform(put("/api/user/auth/send-reset-password-otp")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(dto)))
                .andExpect(status().isOk());
    }

    @Test
    void sendResetOtp_unknownEmail_returnsNotFound() throws Exception {
        EmailDTO dto = new EmailDTO();
        dto.setEmail("nobody@example.com");

        mockMvc.perform(put("/api/user/auth/send-reset-password-otp")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(dto)))
                .andExpect(status().isNotFound());
    }

    @Test
    void verifyResetOtp_success() throws Exception {
        User user = createUser("userA");
        user.setResetCode("123456");
        user.setResetCodeExpirationTime(Instant.now().plus(10, ChronoUnit.MINUTES));
        userRepository.save(user);

        OTPValidationDTO dto = new OTPValidationDTO();
        dto.setEmail(user.getEmail());
        dto.setOtp("123456");

        mockMvc.perform(put("/api/user/auth/verify-reset-otp")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(dto)))
                .andExpect(status().isOk());
    }

    @Test
    void verifyResetOtp_wrongCode_returnsBadRequest() throws Exception {
        User user = createUser("userA");
        user.setResetCode("123456");
        user.setResetCodeExpirationTime(Instant.now().plus(10, ChronoUnit.MINUTES));
        userRepository.save(user);

        OTPValidationDTO dto = new OTPValidationDTO();
        dto.setEmail(user.getEmail());
        dto.setOtp("654321");

        mockMvc.perform(put("/api/user/auth/verify-reset-otp")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(dto)))
                .andExpect(status().isBadRequest());
    }

    @Test
    void resetPassword_success() throws Exception {
        User user = createUser("userA");
        user.setResetCode("123456");
        user.setResetCodeExpirationTime(Instant.now().plus(10, ChronoUnit.MINUTES));
        userRepository.save(user);

        ResetPasswordDTO dto = new ResetPasswordDTO();
        dto.setEmail(user.getEmail());
        dto.setOtp("123456");
        dto.setPassword("password");

        mockMvc.perform(put("/api/user/auth/reset-password")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(dto)))
                .andExpect(status().isOk());

        User updatedUser = userRepository.findByEmailIgnoreCase(user.getEmail()).orElseThrow();
        assertTrue(PASSWORD_ENCODER.matches(dto.getPassword(), updatedUser.getPassword()));
        assertFalse(PASSWORD_ENCODER.matches(DEFAULT_PASSWORD, updatedUser.getPassword()));
        assertNull(updatedUser.getResetCode());
        assertNull(updatedUser.getResetCodeExpirationTime());
        assertNotNull(obtainRefreshToken(user.getEmail(), dto.getPassword()));
        assertLoginRejected(user.getEmail(), DEFAULT_PASSWORD);
    }

    @Test
    void resetPassword_thirtyThreeCharacterPassword_returnsNotAcceptableWithoutChangingState() throws Exception {
        User user = createUser("userA");
        user.setResetCode("123456");
        user.setResetCodeExpirationTime(Instant.now().plus(10, ChronoUnit.MINUTES));
        userRepository.save(user);
        User storedUser = userRepository.findByEmailIgnoreCase(user.getEmail()).orElseThrow();
        String originalPasswordHash = storedUser.getPassword();
        Instant originalResetExpiration = storedUser.getResetCodeExpirationTime();

        ResetPasswordDTO dto = new ResetPasswordDTO();
        dto.setEmail(user.getEmail());
        dto.setOtp("123456");
        dto.setPassword("x".repeat(33));

        mockMvc.perform(put("/api/user/auth/reset-password")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(dto)))
                .andExpect(status().isNotAcceptable())
                .andExpect(jsonPath(
                        validationError("password", PASSWORD_LENGTH_MESSAGE),
                        hasSize(1)
                ));

        User unchangedUser = userRepository.findByEmailIgnoreCase(user.getEmail()).orElseThrow();
        assertEquals(originalPasswordHash, unchangedUser.getPassword());
        assertEquals("123456", unchangedUser.getResetCode());
        assertEquals(originalResetExpiration, unchangedUser.getResetCodeExpirationTime());
    }

    @Test
    void resetPassword_unknownEmail_returnsNotFound() throws Exception {
        ResetPasswordDTO dto = new ResetPasswordDTO();
        dto.setEmail("nobody@example.com");
        dto.setOtp("123456");
        dto.setPassword("Abcd1234#");

        mockMvc.perform(put("/api/user/auth/reset-password")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(dto)))
                .andExpect(status().isNotFound());
    }

    @Test
    void resetPassword_wrongOtp_returnsBadRequest() throws Exception {
        User user = createUser("userA");
        user.setResetCode("123456");
        user.setResetCodeExpirationTime(Instant.now().plus(10, ChronoUnit.MINUTES));
        userRepository.save(user);

        ResetPasswordDTO dto = new ResetPasswordDTO();
        dto.setEmail(user.getEmail());
        dto.setOtp("654321");
        dto.setPassword("Abcd1234#");

        mockMvc.perform(put("/api/user/auth/reset-password")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(dto)))
                .andExpect(status().isBadRequest());
    }

    // Regression guard: an expired reset OTP must be rejected (previously reset skipped the expiry check).
    @Test
    void resetPassword_expiredOtp_returnsBadRequest() throws Exception {
        User user = createUser("userA");
        user.setResetCode("123456");
        user.setResetCodeExpirationTime(Instant.now().minus(1, ChronoUnit.MINUTES));
        userRepository.save(user);

        ResetPasswordDTO dto = new ResetPasswordDTO();
        dto.setEmail(user.getEmail());
        dto.setOtp("123456");
        dto.setPassword("Abcd1234#");

        mockMvc.perform(put("/api/user/auth/reset-password")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(dto)))
                .andExpect(status().isBadRequest());
    }

    // ---------- change password ----------

    @Test
    void changePassword_ownAccount_returnsOk() throws Exception {
        User user = createUser("userA");
        authAs(user);

        ChangePasswordDTO dto = new ChangePasswordDTO();
        dto.setEmail(user.getEmail());
        dto.setCurrentPassword(DEFAULT_PASSWORD);
        dto.setNewPassword("password");

        mockMvc.perform(put("/api/user/auth/change-password")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(dto)))
                .andExpect(status().isOk());

        User updatedUser = userRepository.findByEmailIgnoreCase(user.getEmail()).orElseThrow();
        assertTrue(PASSWORD_ENCODER.matches(dto.getNewPassword(), updatedUser.getPassword()));
        assertFalse(PASSWORD_ENCODER.matches(DEFAULT_PASSWORD, updatedUser.getPassword()));
        assertNotNull(obtainRefreshToken(user.getEmail(), dto.getNewPassword()));
        assertLoginRejected(user.getEmail(), DEFAULT_PASSWORD);
    }

    @Test
    void changePassword_blankNewPassword_returnsNotAcceptableWithoutChangingPassword() throws Exception {
        User user = createUser("userA");
        authAs(user);
        String originalPasswordHash = user.getPassword();

        ChangePasswordDTO dto = new ChangePasswordDTO();
        dto.setEmail(user.getEmail());
        dto.setCurrentPassword(DEFAULT_PASSWORD);
        dto.setNewPassword("        ");

        mockMvc.perform(put("/api/user/auth/change-password")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(dto)))
                .andExpect(status().isNotAcceptable())
                .andExpect(jsonPath(
                        validationError("newPassword", PASSWORD_REQUIRED_MESSAGE),
                        hasSize(1)
                ));

        User unchangedUser = userRepository.findByEmailIgnoreCase(user.getEmail()).orElseThrow();
        assertEquals(originalPasswordHash, unchangedUser.getPassword());
    }

    @Test
    void changePassword_wrongCurrentPassword_returnsUnauthorizedOrBadRequest() throws Exception {
        User user = createUser("userA");
        authAs(user);

        ChangePasswordDTO dto = new ChangePasswordDTO();
        dto.setEmail(user.getEmail());
        dto.setCurrentPassword("WrongPass1!");
        dto.setNewPassword("NewPass123#");

        mockMvc.perform(put("/api/user/auth/change-password")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(dto)))
                .andExpect(status().is4xxClientError());
    }

    @Test
    void changePassword_otherAccount_returnsBadRequest() throws Exception {
        User userA = createUser("userA");
        User userB = createUser("userB");
        authAs(userA);

        ChangePasswordDTO dto = new ChangePasswordDTO();
        dto.setEmail(userB.getEmail());
        dto.setCurrentPassword(DEFAULT_PASSWORD);
        dto.setNewPassword("NewPass123#");

        mockMvc.perform(put("/api/user/auth/change-password")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(dto)))
                .andExpect(status().isBadRequest());
    }

    // ---------- get user(s) ----------

    @Test
    void getUserById_self_returnsProfile() throws Exception {
        User user = createUser("userA");
        authAs(user);

        mockMvc.perform(get("/api/user/auth/{id}", user.getUserId()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.username").value(user.getUsername()));
    }

    @Test
    void getUserById_whenBlocked_returnsForbidden() throws Exception {
        User userA = createUser("userA");
        User userB = createUser("userB");
        blockRepository.save(TestDataUtil.block(userA.getUserId(), userB.getUserId()));
        authAs(userA);

        mockMvc.perform(get("/api/user/auth/{id}", userB.getUserId()))
                .andExpect(status().isForbidden());
    }

    @Test
    void getUsersByPrefix_returnsMatching() throws Exception {
        User userA = createUser("testUserA");
        createUser("testUserB");
        createUser("otherUser");
        authAs(userA);

        mockMvc.perform(get("/api/user/auth/users/{prefix}", "test")
                        .param("page", "0")
                        .param("size", "10"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content.length()").value(2));
    }

    // ---------- update profile ----------

    @Test
    void updateProfile_ownAccount_returnsUpdated() throws Exception {
        User user = createUser("userA");
        authAs(user);

        UpdateUserProfileDTO dto = new UpdateUserProfileDTO();
        dto.setName("Updated Name");
        dto.setBio("Updated Bio");

        mockMvc.perform(patch("/api/user/auth/{id}", user.getUserId())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(dto)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.name").value("Updated Name"))
                .andExpect(jsonPath("$.bio").value("Updated Bio"));
    }

    @Test
    void updateProfile_otherAccount_returnsBadRequest() throws Exception {
        User user = createUser("userA");
        authAs(user);

        UpdateUserProfileDTO dto = new UpdateUserProfileDTO();
        dto.setName("Updated Name");

        mockMvc.perform(patch("/api/user/auth/{id}", UUID.randomUUID())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(dto)))
                .andExpect(status().isBadRequest());
    }

    // ---------- logout ----------

    @Test
    void logout_ownAccount_returnsOk() throws Exception {
        User user = createUser("userA");
        String refreshToken = obtainRefreshToken(user.getEmail(), DEFAULT_PASSWORD);
        authAs(user);

        LogoutDTO dto = new LogoutDTO(refreshToken);

        mockMvc.perform(post("/api/user/auth/logout")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(dto)))
                .andExpect(status().isOk());
    }

    @Test
    void logout_missingRefreshToken_returnsNotAcceptable() throws Exception {
        User user = createUser("logoutMissingToken");
        authAs(user);

        mockMvc.perform(post("/api/user/auth/logout")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new LogoutDTO())))
                .andExpect(status().isNotAcceptable());
    }

    @Test
    void logout_foreignRefreshToken_returnsForbidden() throws Exception {
        User userA = createUser("logoutOwner");
        User userB = createUser("logoutVictim");
        String victimRefresh = obtainRefreshToken(userB.getEmail(), DEFAULT_PASSWORD);
        authAs(userA);

        LogoutDTO dto = new LogoutDTO(victimRefresh);

        mockMvc.perform(post("/api/user/auth/logout")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(dto)))
                .andExpect(status().isForbidden());
    }

    // ---------- delete ----------

    @Test
    void deleteUser_ownAccount_returnsOk() throws Exception {
        User user = createUser("userA");
        authAs(user);

        EmailDTO dto = new EmailDTO();
        dto.setEmail(user.getEmail());

        mockMvc.perform(delete("/api/user/auth/delete")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(dto)))
                .andExpect(status().isOk());
    }

    @Test
    void deleteUser_unknownEmail_returnsNotFound() throws Exception {
        authAsNonUser();

        EmailDTO dto = new EmailDTO();
        dto.setEmail("nobody@example.com");

        mockMvc.perform(delete("/api/user/auth/delete")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(dto)))
                .andExpect(status().isNotFound());
    }

    // ---------- block / unblock ----------

    @Test
    void blockUser_existing_returnsOk() throws Exception {
        User user = createUser("userA");
        SystemBlockUserDTO dto = new SystemBlockUserDTO();
        dto.setEmail(user.getEmail());

        mockMvc.perform(post("/api/user/auth/block")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(dto)))
                .andExpect(status().isOk());
    }

    @Test
    void blockUser_unknown_returnsNotFound() throws Exception {
        SystemBlockUserDTO dto = new SystemBlockUserDTO();
        dto.setEmail("nobody@example.com");

        mockMvc.perform(post("/api/user/auth/block")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(dto)))
                .andExpect(status().isNotFound());
    }

    @Test
    void unblockUser_blocked_returnsOk() throws Exception {
        User user = createUser("userA");
        user.setBlocked(true);
        userRepository.save(user);

        SystemBlockUserDTO dto = new SystemBlockUserDTO();
        dto.setEmail(user.getEmail());

        mockMvc.perform(post("/api/user/auth/unblock")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(dto)))
                .andExpect(status().isOk());
    }

}
