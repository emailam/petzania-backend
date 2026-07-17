package com.example.fauna.user.service;

import com.example.fauna._common.TokenDTO;
import com.example.fauna.user.dto.*;
import com.example.fauna.user.dto.login.LoginUserDTO;
import com.example.fauna.user.dto.login.LogoutDTO;
import com.example.fauna.user.dto.login.ResponseLoginDTO;
import com.example.fauna.user.dto.password.ChangePasswordDTO;
import com.example.fauna.user.entity.User;
import jakarta.transaction.Transactional;
import org.springframework.data.domain.Page;


import java.util.UUID;

@Transactional
public interface IUserService {

    UserProfileDTO registerUser(RegisterUserDTO registerUserDTO);

    void sendVerificationCode(String email);

    void sendDeactivationMessage(String email);

    ProfilePictureDTO getProfilePictureURLByUserId(UUID requesterId, UUID userId);
    Page<UserProfileDTO> getUsers(UUID requesterId, int page, int size, String sortBy, String direction);

    Page<UserProfileDTO> getUsersByPrefixUsername(UUID requesterId, int page, int size, String sortBy, String direction, String prefix);

    void sendResetPasswordOTP(EmailDTO emailDTO);

    void verifyResetOTP(String email, String otp);

    void resetPassword(String email, String otp, String newPassword);

    UserProfileDTO getUserById(UUID requesterId, UUID userId);
  
    void deleteUser(EmailDTO emailDTO);
  
    void sendDeleteConfirmation(User user);

    User saveUser(User user);

    ResponseLoginDTO login(LoginUserDTO loginUserDTO);

    TokenDTO refreshToken(String refreshToken);

    void logout(LogoutDTO logoutDTO);

    void blockUser(SystemBlockUserDTO systemBlockUserDTO);

    void unblockUser(SystemBlockUserDTO systemBlockUserDTO);

    void changePassword(ChangePasswordDTO changePasswordDTO);

    void deleteAll();

    void verifyCode(OTPValidationDTO otpValidationDTO);

    boolean userExistsById(UUID userId);

    UserProfileDTO updateUserById(UUID userId, UpdateUserProfileDTO updateUserProfileDto);

    User getUser(UUID userId);

}
