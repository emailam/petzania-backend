package com.example.fauna.user.service.contract;

import com.example.fauna.user.model.dto.user.RegisterUserDTO;
import com.example.fauna.user.model.dto.user.UserCoreCacheDTO;
import com.example.fauna.user.model.dto.user.ConciseUserDTO;
import com.example.fauna.user.model.dto.user.UserProfileDTO;
import com.example.fauna.user.model.entity.User;

public interface IUserConversionService {
    UserProfileDTO mapToUserProfileDto(User user);

    UserProfileDTO mapToUserProfileDto(UserCoreCacheDTO core);

    User mapToUser(RegisterUserDTO registerUserDTO);

    ConciseUserDTO mapToUserDTO(User user);
}
