package com.example.registrationmodule.service.friends_and_chats;

import com.example.registrationmodule.model.dto.friend.BlockDTO;
import com.example.registrationmodule.model.dto.friend.FollowDTO;
import com.example.registrationmodule.model.dto.friend.FriendDTO;
import com.example.registrationmodule.model.dto.friend.FriendRequestDTO;
import com.example.registrationmodule.model.entity.friends_and_chats.Friendship;
import com.example.registrationmodule.model.entity.user_management.User;
import org.springframework.data.domain.Page;

import java.util.UUID;

public interface IFriendService {
    FriendRequestDTO sendFriendRequest(UUID senderId, UUID receiveId);

    FriendDTO acceptFriendRequest(UUID requestId, UUID receiverId);

    void cancelFriendRequest(UUID requestId, UUID userId);

    Friendship createFriendship(User user1, User user2);

    void removeFriend(UUID userId, UUID friendId);

    void unblockUser(UUID blockerId, UUID blockedId);

    BlockDTO blockUser(UUID blockerId, UUID blockedId);

    void unfollowUser(UUID followerId, UUID followedId);

    FollowDTO followUser(UUID followerId, UUID followedId);

    boolean isFriendshipExists(User user1, User user2);

    boolean isFriendshipExistsByUsersId(UUID userId1, UUID userId2);

    boolean isBlockingExists(UUID userId1, UUID userId2);

    boolean isFollowingExists(UUID follower, UUID followed);

    UUID isFriendRequestExists(UUID sender, UUID receiver);

    Page<FollowDTO> getFollowing(UUID userId, int page, int size, String sortBy, String direction);

    Page<FollowDTO> getFollowers(UUID userId, int page, int size, String sortBy, String direction);

    Page<BlockDTO> getBlockedUsers(UUID userId, int page, int size, String sortBy, String direction);

    Page<FriendDTO> getFriendships(UUID userId, int page, int size, String sortBy, String direction);

    Page<FriendRequestDTO> getReceivedFriendRequests(UUID userId, int page, int size, String sortBy, String direction);

    int getFollowingCount(UUID userId);

    int getFollowersCount(UUID userId);

    int getBlockedUsersCount(UUID userId);

    int getNumberOfFriends(UUID userId);
}
