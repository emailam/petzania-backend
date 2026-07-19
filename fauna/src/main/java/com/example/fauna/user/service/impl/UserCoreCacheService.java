package com.example.fauna.user.service.impl;

import com.example.fauna.user.model.exception.UserNotFound;
import com.example.fauna.user.repository.UserRepository;
import com.example.fauna.user.model.dto.user.UserCoreCacheDTO;
import com.example.fauna.user.model.entity.User;
import lombok.RequiredArgsConstructor;
import org.springframework.cache.annotation.CacheEvict;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.stereotype.Service;

import java.util.UUID;

import static com.example.fauna._common.constant.CommonConstants.USER_CORE_CACHE_NAME;

@Service
@RequiredArgsConstructor
public class UserCoreCacheService {

    private final UserRepository userRepository;

    // we can utilize this mooooore bro, just use the get for getting users would be better use it as a generic get user if possible
    @Cacheable(value = USER_CORE_CACHE_NAME, key = "#userId")
    public UserCoreCacheDTO get(UUID userId) {
        User user = userRepository.findById(userId)
                .orElseThrow(() -> new UserNotFound("User does not exist"));
        return new UserCoreCacheDTO(
                user.getUserId(),
                user.getUsername(),
                user.getEmail().toLowerCase(),
                user.getName(),
                user.getBio(),
                user.getProfilePictureMediaId(),
                user.isBlocked(),
                user.getCreatedAt(),
                user.getUpdatedAt()
        );
    }

    @CacheEvict(value = USER_CORE_CACHE_NAME, key = "#userId")
    public void evict(UUID userId) {
    }
}
