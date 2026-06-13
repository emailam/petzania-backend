package com.example.fauna.service.friends_and_chats;

import com.example.fauna.model.dto.friend.BlockDTO;
import com.example.fauna.model.dto.friend.FollowDTO;
import org.springframework.data.domain.Page;

import java.util.UUID;

public interface IFriendService {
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
