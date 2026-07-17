package com.example.fauna.user.service;

import com.example.fauna.admin.Admin;
import com.example.fauna.admin.AdminDTO;
import com.example.fauna.user.dto.UserCoreCacheDTO;
import com.example.fauna.user.dto.ConciseUserDTO;
import com.example.fauna.user.dto.UserProfileDTO;
import com.example.fauna.user.dto.RegisterUserDTO;
import com.example.fauna.user.entity.User;
import jakarta.transaction.Transactional;
import lombok.AllArgsConstructor;
import org.springframework.stereotype.Service;

import java.util.stream.Collectors;

@Service
@AllArgsConstructor
@Transactional
public class UserConversionService implements IUserConversionService {
    @Override
    public UserProfileDTO mapToUserProfileDto(User user) {
        if (user == null) {
            return null;
        }

        return new UserProfileDTO(
                user.getUserId(),
                user.getUsername(),
                user.getEmail().toLowerCase(),
                user.getName(),
                user.getBio(),
                resolveUrl(user.getProfilePictureMediaId()),
                petRepository.findByUserId(user.getUserId()).stream().map(this::mapToPetDto).collect(Collectors.toList()),
                user.isBlocked(),
                presenceService.isOnline(user.getUserId())
        );
    }

    @Override
    public UserProfileDTO mapToUserProfileDto(UserCoreCacheDTO core) {
        if (core == null) {
            return null;
        }
        return new UserProfileDTO(
                core.getUserId(),
                core.getUsername(),
                core.getEmail(),
                core.getName(),
                core.getBio(),
                resolveUrl(core.getProfilePictureMediaId()),
                petRepository.findByUserId(core.getUserId()).stream().map(this::mapToPetDto).toList(),
                core.isBlocked(),
                presenceService.isOnline(core.getUserId())
        );
    }


    @Override
    public AdminDTO mapToAdminDTO(Admin admin) {
        if (admin == null) {
            return null;
        }

        return new AdminDTO(
                admin.getAdminId(),
                admin.getUsername(),
                admin.getPassword(),
                admin.getRole()
        );
    }


    @Override
    public Admin mapToAdmin(AdminDTO adminDTO) {
        Admin admin = new Admin();
        admin.setUsername(adminDTO.getUsername());
        admin.setPassword(adminDTO.getPassword());
        admin.setRole(adminDTO.getAdminRole());
        return admin;
    }

    @Override
    public User mapToUser(RegisterUserDTO registerUserDTO) {
        User user = new User();
        user.setUsername(registerUserDTO.getUsername());
        user.setEmail(registerUserDTO.getEmail().toLowerCase());
        user.setPassword(registerUserDTO.getPassword());
        return user;
    }

    @Override
    public ConciseUserDTO mapToUserDTO(User user) {
        if (user == null) return null;

        return ConciseUserDTO.builder()
                .userId(user.getUserId())
                .username(user.getUsername())
                .email(user.getEmail())
                .build();
    }
}
