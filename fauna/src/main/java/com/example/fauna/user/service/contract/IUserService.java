package com.example.fauna.user.service.contract;

import com.example.fauna._common.model.dto.TokenDTO;
import com.example.fauna.user.model.dto.email.EmailDTO;
import com.example.fauna.user.model.dto.login.LoginUserDTO;
import com.example.fauna.user.model.dto.login.LogoutDTO;
import com.example.fauna.user.model.dto.login.UserResponseLoginDTO;
import com.example.fauna.user.model.dto.otp.OTPValidationDTO;
import com.example.fauna.user.model.dto.password.ChangePasswordDTO;
import com.example.fauna.user.model.dto.profile_picture.ProfilePictureDTO;
import com.example.fauna.user.model.dto.user.RegisterUserDTO;
import com.example.fauna.user.model.dto.user.SystemBlockUserDTO;
import com.example.fauna.user.model.dto.user.UpdateUserProfileDTO;
import com.example.fauna.user.model.dto.user.UserProfileDTO;
import com.example.fauna.user.model.entity.User;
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

    Page<UserProfileDTO> getSuggestedUsers(UUID requesterId, int page, int size);

    void sendResetPasswordOTP(EmailDTO emailDTO);

    void verifyResetOTP(String email, String otp);

    void resetPassword(String email, String otp, String newPassword);

    UserProfileDTO getUserById(UUID requesterId, UUID userId);
  
    void deleteUser(EmailDTO emailDTO);
  
    void sendDeleteConfirmation(User user);

    User saveUser(User user);

    UserResponseLoginDTO login(LoginUserDTO loginUserDTO);

    TokenDTO refreshToken(String refreshToken);

    void logout(LogoutDTO logoutDTO, String principalEmail, String accessToken);

    void blockUser(SystemBlockUserDTO systemBlockUserDTO);

    void unblockUser(SystemBlockUserDTO systemBlockUserDTO);

    void changePassword(ChangePasswordDTO changePasswordDTO);

    void deleteAll();

    void verifyCode(OTPValidationDTO otpValidationDTO);

    boolean userExistsById(UUID userId);

    UserProfileDTO updateUserById(UUID userId, UpdateUserProfileDTO updateUserProfileDto);

    User getUser(UUID userId);

}
