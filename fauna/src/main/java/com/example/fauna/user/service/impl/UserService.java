package com.example.fauna.user.service.impl;

import com.example.fauna._common.model.exception.RefreshTokenNotValid;
import com.example.fauna._common.model.dto.TokenDTO;
import com.example.fauna._common.model.exception.UserAccessDenied;
import com.example.fauna._common.service.contract.IPresenceService;
import com.example.fauna._common.service.impl.JWTService;
import com.example.fauna._common.service.impl.RefreshTokenService;
import com.example.fauna.cloud.model.enums.MediaPurpose;
import com.example.fauna.social.repository.BlockRepository;
import com.example.fauna.cloud.service.impl.MediaService;
import com.example.fauna.user.model.dto.email.EmailDTO;
import com.example.fauna.user.model.dto.email.EmailRequestDTO;
import com.example.fauna.user.model.dto.login.LoginUserDTO;
import com.example.fauna.user.model.dto.login.LogoutDTO;
import com.example.fauna.user.model.dto.login.UserResponseLoginDTO;
import com.example.fauna.user.model.dto.otp.OTPValidationDTO;
import com.example.fauna.user.model.dto.password.ChangePasswordDTO;
import com.example.fauna.user.model.dto.profile_picture.ProfilePictureDTO;
import com.example.fauna.user.model.dto.user.*;
import com.example.fauna.user.model.entity.User;
import com.example.fauna.user.model.exception.*;
import com.example.fauna.user.repository.UserRepository;
import com.example.fauna.user.service.contract.IEmailService;
import com.example.fauna.user.service.contract.IUserConversionService;
import com.example.fauna.user.service.contract.IUserService;
import io.jsonwebtoken.JwtException;
import jakarta.transaction.Transactional;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.*;
import java.util.Optional;
import java.util.UUID;

@Service
@Transactional
@RequiredArgsConstructor
@Slf4j
public class UserService implements IUserService {

    private final IUserConversionService converter;
    private final UserRepository userRepository;
    private final RefreshTokenService refreshTokenService;
    private final BlockRepository blockRepository;
    private final IEmailService emailService;
    private final JWTService jwtService;
    private final AuthenticationManager authenticationManager;
    private final IPresenceService presenceService;
    private final UserCoreCacheService userCoreCacheService;
    private final UserDeletionOrchestrator userDeletionOrchestrator;
    private final MediaService mediaService;


    @Value("${spring.email.sender}")
    private String emailSender;

    private final BCryptPasswordEncoder passwordEncoder = new BCryptPasswordEncoder(12);

    private static final java.security.SecureRandom OTP_RANDOM = new java.security.SecureRandom();

    private static String generateOtp() {
        return String.format("%06d", OTP_RANDOM.nextInt(1_000_000));
    }

    @Override
    public UserProfileDTO registerUser(RegisterUserDTO registerUserDTO) {
        // convert to regular user.
        User user = converter.mapToUser(registerUserDTO);
        if (userRepository.existsByUsernameIncludingDeleted(user.getUsername())) {
            throw new UserUsernameAlreadyExists("Username '" + user.getUsername() + "' already exists");
        } else if (userRepository.existsByEmailIncludingDeleted(user.getEmail())) {
            throw new EmailAlreadyExists("Email already registered");
        } else {
            user.setPassword(passwordEncoder.encode(user.getPassword()));
            user.setVerified(false);
            User savedUser = userRepository.save(user);
        }

        // send verification code.
        try {
            sendVerificationCode(user.getEmail());
        } catch (Exception e) {
            log.error("verification email failed", e);
            // Don't throw the exception here to avoid breaking the registration flow
            // The user is already saved, we just couldn't send the email
        }

        return converter.mapToUserProfileDto(user);
    }

    @Override
    public Page<UserProfileDTO> getUsers(UUID requesterId, int page, int size, String sortBy, String direction) {
        Sort sort = direction.equalsIgnoreCase("desc") ? Sort.by(sortBy).descending() : Sort.by(sortBy).ascending();
        Pageable pageable = PageRequest.of(page, size, sort);

        return userRepository.findAllExcludingBlocked(requesterId, pageable)
                .map(converter::mapToUserProfileDto);
    }

    @Override
    public Page<UserProfileDTO> getUsersByPrefixUsername(UUID requesterId, int page, int size, String sortBy, String direction, String prefix) {
        Sort sort = direction.equalsIgnoreCase("desc") ? Sort.by(sortBy).descending() : Sort.by(sortBy).ascending();
        Pageable pageable = PageRequest.of(page, size, sort);

        return userRepository.findByUsernameStartingWithIgnoreCaseExcludingBlocked(prefix, requesterId, pageable)
                .map(converter::mapToUserProfileDto);
    }

    @Override
    public Page<UserProfileDTO> getSuggestedUsers(UUID requesterId, int page, int size) {
        Pageable pageable = PageRequest.of(page, size);
        return userRepository.findSuggestedByFollowerCount(requesterId, pageable)
                .map(converter::mapToUserProfileDto);
    }

    @Override
    public UserProfileDTO getUserById(UUID requesterId, UUID userId) {
        if (blockRepository.existsByBlockerIdAndBlockedId(requesterId, userId) || blockRepository.existsByBlockerIdAndBlockedId(userId, requesterId)) {
            throw new UserAccessDenied("Cannot Perform This Operation Due To Existence Of Blocking");
        }
        return converter.mapToUserProfileDto(userCoreCacheService.get(userId));
    }

    @Override
    public void deleteUser(EmailDTO emailDTO) {
        User user = userRepository.findByEmailIgnoreCase(emailDTO.getEmail()).orElseThrow(() -> new UserNotFound("User does not exist"));

        // Send delete email
        sendDeleteConfirmation(user);

        UUID userId = user.getUserId();

        // Soft delete the user row (terminal deactivation), then cascade to all related data.
        userRepository.deleteByEmail(user.getEmail());
        userDeletionOrchestrator.softDeleteUserData(userId);
    }

    @Override
    public void sendDeleteConfirmation(User user) {
        EmailRequestDTO emailRequestDTO = new EmailRequestDTO();
        emailRequestDTO.setTo(user.getEmail());
        emailRequestDTO.setFrom(emailSender);
        emailRequestDTO.setSubject("Account Deletion Confirmation");
        emailRequestDTO.setBody(
                "Dear " + user.getUsername() + ",\n\n" +
                        "We regret to inform you that your account has been deleted from our system.\n\n" +
                        "If this was a mistake or you have any questions, please contact our support team.\n\n" +
                        "Best regards,\n" +
                        "Petzania Team."
        );

        // send the email
        emailService.sendEmail(emailRequestDTO);
    }

    @Override
    public User saveUser(User user) {
        user.setPassword(passwordEncoder.encode(user.getPassword()));
        return userRepository.save(user);
    }

    @Override
    public UserResponseLoginDTO login(LoginUserDTO loginUserDTO) {
        User user = userRepository.findByEmailIgnoreCase(loginUserDTO.getEmail()).orElseThrow(() -> new InvalidUserCredentials("Email is incorrect"));

        Authentication authentication = authenticationManager.authenticate(new UsernamePasswordAuthenticationToken(user.getEmail(), loginUserDTO.getPassword()));
        if (authentication.isAuthenticated()) {
            if (!user.isVerified()) {
                throw new UserNotVerified("User is not verified");
            }

            if (user.isBlocked()) {
                throw new UserIsSystematicallyBlocked("User is blocked");
            }

            String message = "Successful login";
            TokenDTO tokenDTO = new TokenDTO(jwtService.generateAccessToken(user.getEmail(), "ROLE_USER"),
                    jwtService.generateRefreshToken(user.getEmail(), "ROLE_USER"));
            UUID userId = user.getUserId();

            return new UserResponseLoginDTO(message, tokenDTO, userId);
        } else {
            log.warn("invalid credentials");
            throw new InvalidUserCredentials("Email or password is incorrect");
        }
    }

    @Override
    public TokenDTO refreshToken(String refreshToken) {
        if (refreshToken == null) {
            throw new RefreshTokenNotValid("There is no refresh token sent");
        }
        if (!jwtService.isRefreshToken(refreshToken)) {
            throw new RefreshTokenNotValid("Token is not a refresh token");
        }
        if (refreshTokenService.isTokenRevoked(refreshToken)) {
            throw new RefreshTokenNotValid("The refresh token is invalid");
        }
        String email = jwtService.extractEmail(refreshToken);
        String role = jwtService.extractRole(refreshToken);
        boolean isExpired = jwtService.isTokenExpired(refreshToken);

        if (email == null || role == null || isExpired) {
            throw new RefreshTokenNotValid("Invalid or expired refresh token");
        }

        User user = userRepository.findByEmailIgnoreCase(email).orElseThrow(() -> new UserNotFound("User does not exist"));
        if (user.isBlocked()) {
            throw new UserIsSystematicallyBlocked("User is blocked, sorry cannot generate a new token");
        }

        String newAccessToken = jwtService.generateAccessToken(email, role);
        return new TokenDTO(newAccessToken, refreshToken);
    }

    @Override
    public void sendResetPasswordOTP(EmailDTO emailDTO) {
        User user = userRepository.findByEmailIgnoreCase(emailDTO.getEmail()).orElseThrow(() -> new UserNotFound("User does not exist"));

        if (user.isBlocked()) {
            throw new UserIsSystematicallyBlocked("User is blocked");
        }

        String otp = generateOtp();
        user.setResetCode(otp);
        user.setResetCodeExpirationTime(Instant.now().plus(10, ChronoUnit.MINUTES));

        EmailRequestDTO emailRequestDTO = new EmailRequestDTO();
        emailRequestDTO.setTo(user.getEmail());
        emailRequestDTO.setFrom(emailSender);
        emailRequestDTO.setSubject("Reset Password OTP");
        emailRequestDTO.setBody(
                "Dear " + user.getUsername() + ",\n\n" +
                        "To reset your password, please use the following One-Time Password (OTP):\n\n" +
                        "🔐 Your OTP: " + otp + "\n\n" +
                        "This code is valid for 10 minutes.\n\n" +
                        "If you did not request this, please ignore this email.\n\n" +
                        "Best regards,\n" +
                        "Petzania Team."
        );

        emailService.sendEmail(emailRequestDTO);
        userRepository.save(user);
    }

    @Override
    public void verifyResetOTP(String email, String otp) {
        User user = userRepository.findByEmailIgnoreCase(email)
                .orElseThrow(() -> new UserNotFound("User does not exist"));

        if (!otp.equals(user.getResetCode())) {
            throw new InvalidOTPCode("Invalid OTP");
        }

        if (user.getResetCodeExpirationTime().isBefore(Instant.now())) {
            throw new ExpiredOTP("OTP has expired");
        }

    }

    @Override
    public void resetPassword(String email, String otp, String newPassword) {
        User user = userRepository.findByEmailIgnoreCase(email)
                .orElseThrow(() -> new UserNotFound("User does not exist"));

        if (user.isBlocked()) {
            throw new UserIsSystematicallyBlocked("User is blocked");
        }

        if (!otp.equals(user.getResetCode())) {
            throw new InvalidOTPCode("Invalid OTP");
        }

        if (user.getResetCodeExpirationTime() == null
                || user.getResetCodeExpirationTime().isBefore(Instant.now())) {
            throw new ExpiredOTP("OTP has expired");
        }

        user.setPassword(passwordEncoder.encode(newPassword));
        user.setResetCode(null);
        user.setResetCodeExpirationTime(null);
        userRepository.save(user);
    }


    @Override
    public void logout(LogoutDTO logoutDTO, String principalEmail, String accessToken) {
        User user = userRepository.findByEmailIgnoreCase(logoutDTO.getEmail()).orElseThrow(() -> new UserNotFound("User does not exist"));

        String refreshToken = logoutDTO.getRefreshToken();
        if (refreshTokenService.isTokenRevoked(refreshToken)) {
            throw new UserAlreadyLoggedOut("User already logged out");
        }

        String subject;
        try {
            if (!jwtService.isRefreshToken(refreshToken)) {
                throw new RefreshTokenNotValid("Refresh token is not valid");
            }
            subject = jwtService.extractEmail(refreshToken);
        } catch (JwtException e) {
            throw new RefreshTokenNotValid("Refresh token is not valid");
        }
        if (subject == null || !subject.equalsIgnoreCase(principalEmail)) {
            throw new UserAccessDenied("You can only logout your own session");
        }

        refreshTokenService.saveToken(refreshToken);
        revokeAccessTokenBestEffort(accessToken);
        presenceService.clear(user.getUserId());
    }

    private void revokeAccessTokenBestEffort(String accessToken) {
        if (accessToken == null || accessToken.isBlank()) {
            return;
        }
        try {
            if (jwtService.isAccessToken(accessToken) && !refreshTokenService.isTokenRevoked(accessToken)) {
                refreshTokenService.saveToken(accessToken);
            }
        } catch (RuntimeException ignored) {
            // still logged out via refresh revoke
        }
    }

    @Override
    public void blockUser(SystemBlockUserDTO systemBlockUserDTO) {
        User user = userRepository.findByEmailIgnoreCase(systemBlockUserDTO.getEmail()).orElseThrow(() -> new UserNotFound("User does not exist"));
        if (user.isBlocked()) {
            throw new UserAlreadySystematicallyBlocked("User is blocked already");
        } else {
            user.setBlocked(true);
            userCoreCacheService.evict(user.getUserId());
            sendDeactivationMessage(user.getEmail());
        }
    }

    @Override
    public void unblockUser(SystemBlockUserDTO systemBlockUserDTO) {
        User user = userRepository.findByEmailIgnoreCase(systemBlockUserDTO.getEmail()).orElseThrow(() -> new UserNotFound("User does not exist"));
        if (user.isBlocked()) {
            user.setBlocked(false);
            userCoreCacheService.evict(user.getUserId());
        } else {
            throw new UserAlreadySystematicallyUnblocked(("User is unblocked already"));
        }
    }

    @Override
    public void changePassword(ChangePasswordDTO changePasswordDTO) {
        User user = userRepository.findByEmailIgnoreCase(changePasswordDTO.getEmail())
                .orElseThrow(() -> new UserNotFound("User does not exist"));
        if (!passwordEncoder.matches(changePasswordDTO.getCurrentPassword(), user.getPassword())) {
            throw new InvalidUserCredentials("Current password is incorrect");
        }
        user.setPassword(passwordEncoder.encode(changePasswordDTO.getNewPassword()));
        userRepository.save(user);
    }

    @Override
    public void deleteAll() {
        List<User> users = userRepository.findAll();
        users.forEach(user -> userDeletionOrchestrator.softDeleteUserData(user.getUserId()));
        userRepository.deleteAll();
    }

    @Override
    public ProfilePictureDTO getProfilePictureURLByUserId(UUID requesterId, UUID userId) {
        if (blockRepository.existsByBlockerIdAndBlockedId(requesterId, userId) || blockRepository.existsByBlockerIdAndBlockedId(userId, requesterId)) {
            throw new UserAccessDenied("Cannot Perform This Operation Due To Existence Of Blocking");
        }
        UserCoreCacheDTO core = userCoreCacheService.get(userId);
        ProfilePictureDTO profilePictureDTO = new ProfilePictureDTO();
        UUID profileMediaId = core.getProfilePictureMediaId();
        profilePictureDTO.setProfilePictureURL(profileMediaId == null ? null
                : mediaService.resolveUrls(List.of(profileMediaId)).stream().findFirst().orElse(null));
        return profilePictureDTO;
    }

    @Override
    public void verifyCode(OTPValidationDTO otpValidationDTO) {
        User user = userRepository.findByEmailIgnoreCase(otpValidationDTO.getEmail()).orElseThrow(() -> new UserNotFound("User does not exist"));
        if (user.isBlocked()) {
            throw new UserIsSystematicallyBlocked("User is blocked");
        }
        if (user.isVerified()) {
            throw new UserAlreadyVerified("User already verified");
        }
        if (!user.getVerificationCode().equals(otpValidationDTO.getOtp())) {
            throw new InvalidOTPCode("Invalid verification code");
        }
        if (user.getExpirationTime().isBefore(Instant.now())) {
            throw new ExpiredOTP("Verification code has expired");
        }

        // mark user as verified
        user.setVerified(true);
        user.setVerificationCode(null);
        user.setExpirationTime(null);

        // save the user in the database
        userRepository.save(user);
    }

    @Override
    public boolean userExistsById(UUID userId) {
        if (userRepository.findById(userId).isPresent()) {
            return true;
        } else {
            return false;
        }
    }

    @Override
    public void sendVerificationCode(String email) {
        User user = userRepository.findByEmailIgnoreCase(email)
                .orElseThrow(() -> new UserNotFound("User does not exist"));

        if (user.isVerified()) {
            throw new UserAlreadyVerified("User already verified");
        }
        if (user.isBlocked()) {
            throw new UserIsSystematicallyBlocked("User is blocked");
        }
        String otp = generateOtp();
        user.setVerificationCode(otp);
        user.setExpirationTime(Instant.now().plus(10, ChronoUnit.MINUTES));

        EmailRequestDTO emailRequestDTO = new EmailRequestDTO();
        emailRequestDTO.setTo(user.getEmail());
        emailRequestDTO.setFrom(emailSender);
        emailRequestDTO.setSubject("Your Verification Code");
        emailRequestDTO.setBody(
                "Dear " + user.getUsername() + ",\n\n" +
                        "To complete your verification, please use the following One-Time Password (OTP):\n\n" +
                        "🔑 Your OTP: " + otp + "\n\n" +
                        "This code is valid for **10 minutes**. If you did not request this, please ignore this email.\n\n" +
                        "Best regards,\n" +
                        "Petzania Team."
        );

        // send the email.
        emailService.sendEmail(emailRequestDTO);

        // save the user in the database.
        userRepository.save(user);
    }

    @Override
    public void sendDeactivationMessage(String email) {
        User user = userRepository.findByEmailIgnoreCase(email).orElseThrow(() -> new UserNotFound("User does not exist"));

        EmailRequestDTO emailRequestDTO = new EmailRequestDTO();
        emailRequestDTO.setTo(user.getEmail());
        emailRequestDTO.setFrom(emailSender);
        emailRequestDTO.setSubject("Account Deactivation Notice");
        emailRequestDTO.setBody(
                "Dear " + user.getUsername() + ",\n\n" +
                        "We would like to inform you that your account has been deactivated.\n\n" +
                        "If you believe this was done in error or have any questions, please contact our support team.\n\n" +
                        "Note: You will not be able to access your account until it is reactivated by an administrator.\n\n" +
                        "Best regards,\n" +
                        "Petzania Team."
        );

        emailService.sendEmail(emailRequestDTO);
    }

    @Override
    public UserProfileDTO updateUserById(UUID userId, UpdateUserProfileDTO updateUserProfileDto) {
        if (!userRepository.existsById(userId)) {
            throw new UserNotFound("User does not exist");
        }

        return userRepository.findById(userId).map(existingUser -> {
            Optional.ofNullable(updateUserProfileDto.getName()).ifPresent(existingUser::setName);
            Optional.ofNullable(updateUserProfileDto.getBio()).ifPresent(existingUser::setBio);
            Optional.ofNullable(updateUserProfileDto.getLatitude()).ifPresent(existingUser::setLatitude);
            Optional.ofNullable(updateUserProfileDto.getLongitude()).ifPresent(existingUser::setLongitude);

            UUID profilePictureMediaId = updateUserProfileDto.getProfilePictureMediaId();
            if (profilePictureMediaId != null) {
                mediaService.assertMediaForPurpose(
                        List.of(profilePictureMediaId), MediaPurpose.PROFILE_PICTURE, userId);
                UUID oldMediaId = existingUser.getProfilePictureMediaId();
                existingUser.setProfilePictureMediaId(profilePictureMediaId);
                User updatedUser = userRepository.save(existingUser);
                userCoreCacheService.evict(userId);
                mediaService.cleanupRemovedMedia(
                        oldMediaId == null ? List.of() : List.of(oldMediaId),
                        List.of(profilePictureMediaId),
                        userId);
                return converter.mapToUserProfileDto(updatedUser);
            }

            User updatedUser = userRepository.save(existingUser);
            userCoreCacheService.evict(userId);
            return converter.mapToUserProfileDto(updatedUser);
        }).orElseThrow(() -> new UserNotFound("User does not exist"));
    }

    public User getUser(UUID userId) {
        return userRepository.findById(userId)
                .orElseThrow(() -> new UserNotFound("User not found with ID: " + userId));
    }
}
