package com.example.fauna.service._impl.user_management;

import com.example.fauna.exception.user.UserNotFound;
import com.example.fauna.model.dto.user.UserCoreCache;
import com.example.fauna.model.entity.user_management.User;
import com.example.fauna.repository.user_management.UserRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.cache.annotation.CacheEvict;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.stereotype.Service;

import java.util.UUID;

import static com.example.fauna.constant.Constants.USER_CORE_CACHE_NAME;

@Service
@RequiredArgsConstructor
public class UserCoreCacheService {

    private final UserRepository userRepository;

    @Cacheable(value = USER_CORE_CACHE_NAME, key = "#userId")
    public UserCoreCache get(UUID userId) {
        User user = userRepository.findById(userId)
                .orElseThrow(() -> new UserNotFound("User does not exist"));
        return new UserCoreCache(
                user.getUserId(),
                user.getUsername(),
                user.getEmail().toLowerCase(),
                user.getName(),
                user.getLoginTimes(),
                user.getBio(),
                user.getProfilePictureURL(),
                user.getPhoneNumber(),
                user.isBlocked()
        );
    }

    @CacheEvict(value = USER_CORE_CACHE_NAME, key = "#userId")
    public void evict(UUID userId) {
    }
}
