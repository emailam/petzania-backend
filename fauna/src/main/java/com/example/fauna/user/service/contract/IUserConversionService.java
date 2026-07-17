package com.example.fauna.user.service;

import com.example.fauna.admin.Admin;
import com.example.fauna.admin.AdminDTO;
import com.example.fauna.user.dto.RegisterUserDTO;
import com.example.fauna.user.dto.UserCoreCacheDTO;
import com.example.fauna.user.dto.ConciseUserDTO;
import com.example.fauna.user.dto.UserProfileDTO;
import com.example.fauna.user.entity.User;

public interface IUserConversionService {
    UserProfileDTO mapToUserProfileDto(User user);

    UserProfileDTO mapToUserProfileDto(UserCoreCacheDTO core);

    AdminDTO mapToAdminDTO(Admin admin);

    Admin mapToAdmin(AdminDTO adminDTO);

    User mapToUser(RegisterUserDTO registerUserDTO);

    ConciseUserDTO mapToUserDTO(User user);
}
