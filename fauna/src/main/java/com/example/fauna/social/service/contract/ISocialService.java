package com.example.fauna.social.service.contract;

import com.example.fauna.social.model.dto.BlockDTO;
import com.example.fauna.social.model.dto.FollowDTO;
import org.springframework.data.domain.Page;

import java.util.UUID;

public interface ISocialService {
    void unblockUser(UUID blockerId, UUID blockedId);

    BlockDTO blockUser(UUID blockerId, UUID blockedId);

    void unfollowUser(UUID followerId, UUID followedId);

    FollowDTO followUser(UUID followerId, UUID followedId);

    boolean isBlockingExists(UUID userId1, UUID userId2);

    boolean isFollowingExists(UUID follower, UUID followed);

    Page<FollowDTO> getFollowing(UUID userId, int page, int size, String sortBy, String direction);

    Page<FollowDTO> getFollowers(UUID userId, int page, int size, String sortBy, String direction);

    Page<BlockDTO> getBlockedUsers(UUID userId, int page, int size, String sortBy, String direction);

    int getFollowingCount(UUID userId);

    int getFollowersCount(UUID userId);

    int getBlockedUsersCount(UUID userId);
}
