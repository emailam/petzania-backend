package com.example.fauna.service;

import com.example.fauna.exception.user.*;
import com.example.fauna.model.entity.friends_and_chats.Block;
import com.example.fauna.model.entity.friends_and_chats.Follow;
import com.example.fauna.model.entity.user_management.User;
import com.example.fauna.repository.friends_and_chats.BlockRepository;
import com.example.fauna.repository.friends_and_chats.FollowRepository;
import com.example.fauna.repository.user_management.UserRepository;
import com.example.fauna.service._impl.friends_and_chats.FriendService;
import com.example.fauna.service._impl.notification.NotificationPublisher;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.MockitoAnnotations;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class FriendServiceTest {

    @Mock
    private UserRepository userRepository;
    @Mock
    private BlockRepository blockRepository;
    @Mock
    private FollowRepository followRepository;
    @Mock
    private IDTOConversionService dtoConversionService;
    @Mock
    private NotificationPublisher notificationPublisher;

    @InjectMocks
    private FriendService friendService;

    @BeforeEach
    void setUp() {
        MockitoAnnotations.openMocks(this);
    }

    @Test
    void followUser_success() {
        UUID followerId = UUID.randomUUID();
        UUID followedId = UUID.randomUUID();
        User follower = new User();
        follower.setUserId(followerId);
        User followed = new User();
        followed.setUserId(followedId);
        Follow follow = Follow.builder().follower(follower).followed(followed).build();

        when(userRepository.findById(followerId)).thenReturn(Optional.of(follower));
        when(userRepository.findById(followedId)).thenReturn(Optional.of(followed));
        when(blockRepository.existsByBlockerAndBlocked(any(), any())).thenReturn(false);
        when(followRepository.existsByFollowerAndFollowed(follower, followed)).thenReturn(false);
        when(followRepository.save(any())).thenReturn(follow);
        when(dtoConversionService.mapToFollowDTO(any())).thenReturn(new com.example.fauna.model.dto.friend.FollowDTO());

        com.example.fauna.model.dto.friend.FollowDTO result = friendService.followUser(followerId, followedId);
        assertNotNull(result);
        verify(followRepository, times(1)).save(any());
        verify(notificationPublisher, times(1)).sendNewFollowerNotification(followerId, followedId, follow.getId(), follower.getUsername());
    }

    @Test
    void followUser_selfFollow_throws() {
        UUID userId = UUID.randomUUID();
        assertThrows(InvalidOperation.class, () -> friendService.followUser(userId, userId));
    }

    @Test
    void followUser_alreadyFollowing_throws() {
        UUID followerId = UUID.randomUUID();
        UUID followedId = UUID.randomUUID();
        User follower = new User();
        follower.setUserId(followerId);
        User followed = new User();
        followed.setUserId(followedId);

        when(userRepository.findById(followerId)).thenReturn(Optional.of(follower));
        when(userRepository.findById(followedId)).thenReturn(Optional.of(followed));
        when(blockRepository.existsByBlockerAndBlocked(any(), any())).thenReturn(false);
        when(followRepository.existsByFollowerAndFollowed(follower, followed)).thenReturn(true);

        assertThrows(FollowingAlreadyExists.class, () -> friendService.followUser(followerId, followedId));
    }

    @Test
    void followUser_blocked_throws() {
        UUID followerId = UUID.randomUUID();
        UUID followedId = UUID.randomUUID();
        User follower = new User();
        follower.setUserId(followerId);
        User followed = new User();
        followed.setUserId(followedId);

        when(userRepository.findById(followerId)).thenReturn(Optional.of(follower));
        when(userRepository.findById(followedId)).thenReturn(Optional.of(followed));
        when(blockRepository.existsByBlockerAndBlocked(any(), any())).thenReturn(true);

        assertThrows(BlockingExist.class, () -> friendService.followUser(followerId, followedId));
    }

    @Test
    void unfollowUser_success() {
        UUID followerId = UUID.randomUUID();
        UUID followedId = UUID.randomUUID();
        User follower = new User();
        follower.setUserId(followerId);
        User followed = new User();
        followed.setUserId(followedId);
        Follow follow = Follow.builder().follower(follower).followed(followed).build();

        when(userRepository.findById(followerId)).thenReturn(Optional.of(follower));
        when(userRepository.findById(followedId)).thenReturn(Optional.of(followed));
        when(followRepository.findByFollowerAndFollowed(follower, followed)).thenReturn(Optional.of(follow));
        doNothing().when(followRepository).delete(follow);

        assertDoesNotThrow(() -> friendService.unfollowUser(followerId, followedId));
        verify(followRepository, times(1)).delete(follow);
    }

    @Test
    void unfollowUser_notFollowing_throws() {
        UUID followerId = UUID.randomUUID();
        UUID followedId = UUID.randomUUID();
        User follower = new User();
        follower.setUserId(followerId);
        User followed = new User();
        followed.setUserId(followedId);

        when(userRepository.findById(followerId)).thenReturn(Optional.of(follower));
        when(userRepository.findById(followedId)).thenReturn(Optional.of(followed));
        when(followRepository.findByFollowerAndFollowed(follower, followed)).thenReturn(Optional.empty());

        assertThrows(FollowingDoesNotExist.class, () -> friendService.unfollowUser(followerId, followedId));
    }

    @Test
    void blockUser_success() {
        UUID blockerId = UUID.randomUUID();
        UUID blockedId = UUID.randomUUID();
        User blocker = new User();
        blocker.setUserId(blockerId);
        User blocked = new User();
        blocked.setUserId(blockedId);
        Block block = Block.builder().blocker(blocker).blocked(blocked).build();

        when(userRepository.findById(blockerId)).thenReturn(Optional.of(blocker));
        when(userRepository.findById(blockedId)).thenReturn(Optional.of(blocked));
        when(blockRepository.existsByBlockerAndBlocked(blocker, blocked)).thenReturn(false);
        when(blockRepository.save(any())).thenReturn(block);
        when(dtoConversionService.mapToBlockDTO(any())).thenReturn(new com.example.fauna.model.dto.friend.BlockDTO());

        com.example.fauna.model.dto.friend.BlockDTO result = friendService.blockUser(blockerId, blockedId);
        assertNotNull(result);
        verify(blockRepository, times(1)).save(any());
    }

    @Test
    void blockUser_alreadyBlocked_throws() {
        UUID blockerId = UUID.randomUUID();
        UUID blockedId = UUID.randomUUID();
        User blocker = new User();
        blocker.setUserId(blockerId);
        User blocked = new User();
        blocked.setUserId(blockedId);

        when(userRepository.findById(blockerId)).thenReturn(Optional.of(blocker));
        when(userRepository.findById(blockedId)).thenReturn(Optional.of(blocked));
        when(blockRepository.existsByBlockerAndBlocked(blocker, blocked)).thenReturn(true);

        assertThrows(BlockingAlreadyExist.class, () -> friendService.blockUser(blockerId, blockedId));
    }

    @Test
    void unblockUser_success() {
        UUID blockerId = UUID.randomUUID();
        UUID blockedId = UUID.randomUUID();
        User blocker = new User();
        blocker.setUserId(blockerId);
        User blocked = new User();
        blocked.setUserId(blockedId);
        Block block = Block.builder().blocker(blocker).blocked(blocked).build();

        when(userRepository.findById(blockerId)).thenReturn(Optional.of(blocker));
        when(userRepository.findById(blockedId)).thenReturn(Optional.of(blocked));
        when(blockRepository.findByBlockerAndBlocked(blocker, blocked)).thenReturn(Optional.of(block));
        doNothing().when(blockRepository).delete(block);

        assertDoesNotThrow(() -> friendService.unblockUser(blockerId, blockedId));
        verify(blockRepository, times(1)).delete(block);
    }

    @Test
    void unblockUser_notBlocked_throws() {
        UUID blockerId = UUID.randomUUID();
        UUID blockedId = UUID.randomUUID();
        User blocker = new User();
        blocker.setUserId(blockerId);
        User blocked = new User();
        blocked.setUserId(blockedId);

        when(userRepository.findById(blockerId)).thenReturn(Optional.of(blocker));
        when(userRepository.findById(blockedId)).thenReturn(Optional.of(blocked));
        when(blockRepository.findByBlockerAndBlocked(blocker, blocked)).thenReturn(Optional.empty());

        assertThrows(BlockingDoesNotExist.class, () -> friendService.unblockUser(blockerId, blockedId));
    }

    @Test
    void getBlockedUsers_returnsCorrectData() {
        UUID userId = UUID.randomUUID();
        User user = new User();
        user.setUserId(userId);
        Block block = Block.builder().blocker(user).blocked(new User()).build();
        org.springframework.data.domain.Page<Block> page = new org.springframework.data.domain.PageImpl<>(List.of(block));
        when(userRepository.findById(userId)).thenReturn(Optional.of(user));
        when(blockRepository.findBlocksByBlocker(eq(user), any())).thenReturn(page);
        when(dtoConversionService.mapToBlockDTO(any())).thenReturn(new com.example.fauna.model.dto.friend.BlockDTO());

        org.springframework.data.domain.Page<com.example.fauna.model.dto.friend.BlockDTO> result = friendService.getBlockedUsers(userId, 0, 10, "createdAt", "asc");
        assertEquals(1, result.getTotalElements());
    }

    @Test
    void getFollowersCount_returnsCorrectCount() {
        UUID userId = UUID.randomUUID();
        User user = new User();
        user.setUserId(userId);
        when(userRepository.findById(userId)).thenReturn(Optional.of(user));
        when(followRepository.countByFollowed(user)).thenReturn(5);
        assertEquals(5, friendService.getFollowersCount(userId));
    }

    @Test
    void getBlockedUsersCount_returnsCorrectCount() {
        UUID userId = UUID.randomUUID();
        User user = new User();
        user.setUserId(userId);
        when(userRepository.findById(userId)).thenReturn(Optional.of(user));
        when(blockRepository.countByBlocker(user)).thenReturn(3);
        assertEquals(3, friendService.getBlockedUsersCount(userId));
    }
}
