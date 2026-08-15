package com.example.fauna.user.service.impl;

import com.example.fauna._common.service.impl.PresenceService;
import com.example.fauna.cloud.service.impl.MediaService;
import com.example.fauna.pet.repository.PetRepository;
import com.example.fauna.pet.service.contract.IPetConversionService;
import com.example.fauna.user.model.dto.user.UserCoreCacheDTO;
import com.example.fauna.user.model.dto.user.ConciseUserDTO;
import com.example.fauna.user.model.dto.user.UserProfileDTO;
import com.example.fauna.user.model.dto.user.RegisterUserDTO;
import com.example.fauna.user.model.entity.User;
import com.example.fauna.user.service.contract.IUserConversionService;
import jakarta.transaction.Transactional;
import lombok.AllArgsConstructor;
import org.springframework.stereotype.Service;

import java.util.stream.Collectors;

@Service
@AllArgsConstructor
@Transactional
public class UserConversionService implements IUserConversionService {
    private final MediaService mediaService;
    private final IPetConversionService petConversionService;
    private final PetRepository petRepository;
    private final PresenceService presenceService;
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
                mediaService.resolveUrl(user.getProfilePictureMediaId()),
                petRepository.findByUserId(user.getUserId()).stream().map(petConversionService::mapToPetDTO).collect(Collectors.toList()),
                user.isBlocked(),
                presenceService.isOnline(user.getUserId()),
                user.getCreatedAt(),
                user.getUpdatedAt()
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
                mediaService.resolveUrl(core.getProfilePictureMediaId()),
                petRepository.findByUserId(core.getUserId()).stream().map(petConversionService::mapToPetDTO).toList(),
                core.isBlocked(),
                presenceService.isOnline(core.getUserId()),
                core.getCreatedAt(),
                core.getUpdatedAt()
        );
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
                .name(user.getName())
                .profilePictureURL(mediaService.resolveUrl(user.getProfilePictureMediaId()))
                .build();
    }
}
