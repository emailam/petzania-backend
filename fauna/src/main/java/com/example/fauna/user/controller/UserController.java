package com.example.fauna.user.controller;

import com.example.fauna._common.annotation.RateLimit;
import com.example.fauna._common.model.dto.RefreshTokenDTO;
import com.example.fauna._common.model.dto.TokenDTO;
import com.example.fauna.user.model.dto.email.EmailDTO;
import com.example.fauna.user.model.dto.login.LoginUserDTO;
import com.example.fauna.user.model.dto.login.LogoutDTO;
import com.example.fauna.user.model.dto.login.UserResponseLoginDTO;
import com.example.fauna.user.model.dto.otp.OTPValidationDTO;
import com.example.fauna.user.model.dto.password.ChangePasswordDTO;
import com.example.fauna.user.model.dto.password.ResetPasswordDTO;
import com.example.fauna.user.model.dto.profile_picture.ProfilePictureDTO;
import com.example.fauna.user.model.dto.signup.SignUpResponseDTO;
import com.example.fauna.user.model.dto.user.RegisterUserDTO;
import com.example.fauna.user.model.dto.user.SystemBlockUserDTO;
import com.example.fauna.user.model.dto.user.UpdateUserProfileDTO;
import com.example.fauna.user.model.misc.UserPrincipal;
import com.example.fauna.user.model.dto.user.UserProfileDTO;
import com.example.fauna.user.service.contract.IUserService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.bind.annotation.*;
import jakarta.validation.Valid;

import java.util.UUID;

import static com.example.fauna._common.constant.CommonConstants.AUTHORIZATION_HEADER;
import static com.example.fauna._common.constant.CommonConstants.PUBLIC_AUTH_RATE_LIMIT_DURATION_SECONDS;
import static com.example.fauna._common.constant.CommonConstants.PUBLIC_AUTH_RATE_LIMIT_REQUESTS;
import static com.example.fauna._common.constant.CommonConstants.STARTING_WITH_STRING;
import static com.example.fauna._common.constant.CommonConstants.START_INDEX;

@RestController
@RequestMapping("/api/user/auth")
@RequiredArgsConstructor
@Tag(name = "User Authentication", description = "Operations related to user authentication and account management")
public class UserController {
    private final IUserService userService;

    @Operation(summary = "Logout user")
    @PostMapping("/logout")
    @RateLimit
    public ResponseEntity<String> logout(
            @RequestBody @Valid LogoutDTO logoutDTO,
            @RequestHeader(value = AUTHORIZATION_HEADER, required = false) String authorization) throws AccessDeniedException {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        Object principal = authentication.getPrincipal();
        if (!(principal instanceof UserPrincipal userPrincipal)) {
            throw new AccessDeniedException("Only the user can do this");
        }
        userService.logout(logoutDTO, userPrincipal, extractBearerToken(authorization));
        return ResponseEntity.ok("User logged out successfully");
    }

    private static String extractBearerToken(String authorization) {
        if (authorization == null || !authorization.startsWith(STARTING_WITH_STRING)) {
            return null;
        }
        return authorization.substring(START_INDEX);
    }

    @Operation(summary = "Resend verification OTP")
    @PostMapping("/resend-otp")
    @RateLimit(requests = PUBLIC_AUTH_RATE_LIMIT_REQUESTS, duration = PUBLIC_AUTH_RATE_LIMIT_DURATION_SECONDS, useClientIp = true)
    public ResponseEntity<String> resendOTP(@RequestBody @Valid EmailDTO emailDTO) {
        userService.sendVerificationCode(emailDTO.getEmail());
        return ResponseEntity.ok("A new OTP was sent");
    }

    @Operation(summary = "Block a user")
    @PostMapping("/block")
    @RateLimit
    public ResponseEntity<String> blockUser(@RequestBody @Valid SystemBlockUserDTO systemBlockUserDTO) {
        userService.blockUser(systemBlockUserDTO);
        return ResponseEntity.ok("User is blocked successfully");
    }

    @Operation(summary = "Unblock a user")
    @PostMapping("/unblock")
    @RateLimit
    public ResponseEntity<String> unblockUser(@RequestBody @Valid SystemBlockUserDTO systemBlockUserDTO) {
        userService.unblockUser(systemBlockUserDTO);
        return ResponseEntity.ok("User is unblocked successfully");
    }

    @Operation(summary = "Login user")
    @PostMapping("/login")
    @RateLimit(requests = PUBLIC_AUTH_RATE_LIMIT_REQUESTS, duration = PUBLIC_AUTH_RATE_LIMIT_DURATION_SECONDS, useClientIp = true)
    public ResponseEntity<UserResponseLoginDTO> login(@RequestBody @Valid LoginUserDTO loginUserDTO) {
        UserResponseLoginDTO token = userService.login(loginUserDTO);
        return ResponseEntity.status(HttpStatus.OK).body(token);
    }


    @Operation(summary = "Refresh authentication token")
    @PostMapping("/refresh-token")
    @RateLimit(requests = PUBLIC_AUTH_RATE_LIMIT_REQUESTS, duration = PUBLIC_AUTH_RATE_LIMIT_DURATION_SECONDS, useClientIp = true)
    public ResponseEntity<TokenDTO> refreshToken(@RequestBody RefreshTokenDTO refreshTokenDTO) {
        return ResponseEntity.status(HttpStatus.OK).body(userService.refreshToken(refreshTokenDTO.getRefreshToken()));
    }

    @Operation(summary = "Register new user")
    @PostMapping("/signup")
    @RateLimit(requests = PUBLIC_AUTH_RATE_LIMIT_REQUESTS, duration = PUBLIC_AUTH_RATE_LIMIT_DURATION_SECONDS, useClientIp = true)
    public ResponseEntity<SignUpResponseDTO> signup(@RequestBody @Valid RegisterUserDTO registerUserDTO) {
        UserProfileDTO userProfileDTO = userService.registerUser(registerUserDTO);
        return ResponseEntity.status(HttpStatus.CREATED).body(new SignUpResponseDTO("User registered successfully", userProfileDTO));
    }

    @Operation(summary = "Check whether a username already exists")
    @GetMapping("/username-exists")
    public ResponseEntity<Boolean> usernameExists(@RequestParam String username) {
        return ResponseEntity.ok(userService.usernameExists(username));
    }

    @Operation(summary = "Update current user profile")
    @PatchMapping("/{id}")
    @RateLimit
    public ResponseEntity<UserProfileDTO> updateUserProfile(@PathVariable("id") UUID userId,
                                                            @RequestBody UpdateUserProfileDTO updateUserProfileDto) throws AccessDeniedException {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        Object principal = authentication.getPrincipal();

        if (principal instanceof UserPrincipal userPrincipal) {
            if (!userPrincipal.getUserId().equals(userId)) {
                throw new AccessDeniedException("You can only update your own profile");
            }
        }

        UserProfileDTO userProfileDTO = userService.updateUserById(userId, updateUserProfileDto);
        return ResponseEntity.ok(userProfileDTO);
    }

    @Operation(summary = "Verify OTP code")
    @PutMapping("/verify")
    @RateLimit(requests = PUBLIC_AUTH_RATE_LIMIT_REQUESTS, duration = PUBLIC_AUTH_RATE_LIMIT_DURATION_SECONDS, useClientIp = true)
    public ResponseEntity<String> verifyCode(@RequestBody @Valid OTPValidationDTO otpValidationDTO) {
        userService.verifyCode(otpValidationDTO);
        return ResponseEntity.ok("OTP verification successful");
    }

    @Operation(summary = "Change user password")
    @PutMapping("/change-password")
    @RateLimit
    public ResponseEntity<String> changePassword(@RequestBody @Valid ChangePasswordDTO changePasswordDTO) throws AccessDeniedException {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        Object principal = authentication.getPrincipal();

        if (principal instanceof UserPrincipal userPrincipal) {
            if (!userPrincipal.getEmail().equals(changePasswordDTO.getEmail())) {
                throw new AccessDeniedException("You can only change your own password");
            }
        }

        userService.changePassword(changePasswordDTO);
        return ResponseEntity.ok("Password changed successfully");
    }

    @Operation(summary = "Send OTP for password reset")
    @PutMapping("/send-reset-password-otp")
    @RateLimit(requests = PUBLIC_AUTH_RATE_LIMIT_REQUESTS, duration = PUBLIC_AUTH_RATE_LIMIT_DURATION_SECONDS, useClientIp = true)
    public ResponseEntity<String> sendResetOTP(@RequestBody EmailDTO emailDTO) {
        userService.sendResetPasswordOTP(emailDTO);
        return ResponseEntity.ok("OTP sent successfully");
    }

    @Operation(summary = "Verify OTP for password reset")
    @PutMapping("/verify-reset-otp")
    @RateLimit(requests = PUBLIC_AUTH_RATE_LIMIT_REQUESTS, duration = PUBLIC_AUTH_RATE_LIMIT_DURATION_SECONDS, useClientIp = true)
    public ResponseEntity<String> verifyResetOTP(@RequestBody OTPValidationDTO otpValidationDTO) {
        userService.verifyResetOTP(otpValidationDTO.getEmail(), otpValidationDTO.getOtp());
        return ResponseEntity.ok("OTP verification successful");
    }

    @Operation(summary = "Reset password using OTP")
    @PutMapping("/reset-password")
    @RateLimit(requests = PUBLIC_AUTH_RATE_LIMIT_REQUESTS, duration = PUBLIC_AUTH_RATE_LIMIT_DURATION_SECONDS, useClientIp = true)
    public ResponseEntity<String> resetPassword(@Valid @RequestBody ResetPasswordDTO resetPasswordDTO) {
        userService.resetPassword(resetPasswordDTO.getEmail(), resetPasswordDTO.getOtp(), resetPasswordDTO.getPassword());
        return ResponseEntity.ok("Password changed successfully");
    }

    @Operation(summary = "Delete user account")
    @DeleteMapping("/delete")
    @RateLimit
    public ResponseEntity<String> deleteUser(@Valid @RequestBody EmailDTO emailDTO) throws AccessDeniedException {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        Object principal = authentication.getPrincipal();

        if (principal instanceof UserPrincipal userPrincipal) {
            if (!userPrincipal.getEmail().equals(emailDTO.getEmail())) {
                throw new AccessDeniedException("You can delete your own account");
            }
        }

        userService.deleteUser(emailDTO);
        return ResponseEntity.ok("User deleted successfully");
    }

    @Operation(summary = "Suggested users sorted by follower count")
    @GetMapping("/suggested")
    @RateLimit
    public ResponseEntity<Page<UserProfileDTO>> getSuggestedUsers(
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "10") int size
    ) {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        Object principal = authentication.getPrincipal();
        UUID requesterId = UUID.randomUUID();
        if (principal instanceof UserPrincipal userPrincipal) {
            requesterId = userPrincipal.getUserId();
        }
        Page<UserProfileDTO> users = userService.getSuggestedUsers(requesterId, page, size);
        return ResponseEntity.ok(users);
    }

    @Operation(summary = "Get users by username prefix")
    @GetMapping("/users/{prefix}")
    @RateLimit
    public ResponseEntity<Page<UserProfileDTO>> getUsersByPrefixUsername(
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "10") int size,
            @RequestParam(defaultValue = "username") String sortBy,
            @RequestParam(defaultValue = "asc") String direction,
            @PathVariable("prefix") String prefix
    ) {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        Object principal = authentication.getPrincipal();
        UUID requesterId = UUID.randomUUID();
        if (principal instanceof UserPrincipal userPrincipal) {
            requesterId = userPrincipal.getUserId();
        }
        Page<UserProfileDTO> users = userService.getUsersByPrefixUsername(requesterId, page, size, sortBy, direction, prefix);
        return users.isEmpty() ? ResponseEntity.noContent().build() : ResponseEntity.ok(users);
    }

    @Operation(summary = "Get user by ID")
    @GetMapping("/{id}")
    @RateLimit
    public ResponseEntity<UserProfileDTO> getUserById(@PathVariable("id") UUID userId) {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        Object principal = authentication.getPrincipal();
        UUID requesterId = UUID.randomUUID();
        if (principal instanceof UserPrincipal userPrincipal) {
            requesterId = userPrincipal.getUserId();
        }
        UserProfileDTO user = userService.getUserById(requesterId, userId);
        return ResponseEntity.ok(user);
    }

    @Operation(summary = "Get Profile Picture By UserID")
    @GetMapping("/profile-picture-url/{id}")
    @RateLimit
    public ResponseEntity<ProfilePictureDTO> getProfilePictureURLByUserId(@PathVariable("id") UUID userId) {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        Object principal = authentication.getPrincipal();
        UUID requesterId = UUID.randomUUID();
        if (principal instanceof UserPrincipal userPrincipal) {
            requesterId = userPrincipal.getUserId();
        }
        ProfilePictureDTO profilePictureDTO = userService.getProfilePictureURLByUserId(requesterId, userId);
        return ResponseEntity.ok(profilePictureDTO);
    }
}
