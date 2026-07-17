package com.example.fauna.service;

import com.example.fauna._social.friend.BlockDTO;
import com.example.fauna._social.friend.FollowDTO;
import com.example.fauna._user.user.*;
import com.example.fauna._social.Block;
import com.example.fauna._social.Follow;
import com.example.fauna._user.User;
import com.example.fauna._social.BlockRepository;
import com.example.fauna._social.FollowRepository;
import com.example.fauna._user.UserRepository;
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
        Follow follow = Follow.builder().followerId(followerId).followedId(followedId).build();

        when(userRepository.findById(followerId)).thenReturn(Optional.of(follower));
        when(userRepository.findById(followedId)).thenReturn(Optional.of(followed));
        when(blockRepository.existsByBlockerIdAndBlockedId(any(), any())).thenReturn(false);
        when(followRepository.existsByFollowerIdAndFollowedId(followerId, followedId)).thenReturn(false);
        when(followRepository.save(any())).thenReturn(follow);
        when(dtoConversionService.mapToFollowDTO(any())).thenReturn(new FollowDTO());

        FollowDTO result = friendService.followUser(followerId, followedId);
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
        when(blockRepository.existsByBlockerIdAndBlockedId(any(), any())).thenReturn(false);
        when(followRepository.existsByFollowerIdAndFollowedId(followerId, followedId)).thenReturn(true);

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
        when(blockRepository.existsByBlockerIdAndBlockedId(any(), any())).thenReturn(true);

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
        Follow follow = Follow.builder().followerId(followerId).followedId(followedId).build();

        when(userRepository.findById(followerId)).thenReturn(Optional.of(follower));
        when(userRepository.findById(followedId)).thenReturn(Optional.of(followed));
        when(followRepository.findByFollowerIdAndFollowedId(followerId, followedId)).thenReturn(Optional.of(follow));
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
        when(followRepository.findByFollowerIdAndFollowedId(followerId, followedId)).thenReturn(Optional.empty());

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
        Block block = Block.builder().blockerId(blockerId).blockedId(blockedId).build();

        when(userRepository.findById(blockerId)).thenReturn(Optional.of(blocker));
        when(userRepository.findById(blockedId)).thenReturn(Optional.of(blocked));
        when(blockRepository.existsByBlockerIdAndBlockedId(blockerId, blockedId)).thenReturn(false);
        when(blockRepository.existsIncludingDeleted(blockerId, blockedId)).thenReturn(false);
        when(blockRepository.save(any())).thenReturn(block);
        when(dtoConversionService.mapToBlockDTO(any())).thenReturn(new BlockDTO());

        BlockDTO result = friendService.blockUser(blockerId, blockedId);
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
        when(blockRepository.existsByBlockerIdAndBlockedId(blockerId, blockedId)).thenReturn(true);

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
        Block block = Block.builder().blockerId(blockerId).blockedId(blockedId).build();

        when(userRepository.findById(blockerId)).thenReturn(Optional.of(blocker));
        when(userRepository.findById(blockedId)).thenReturn(Optional.of(blocked));
        when(blockRepository.findByBlockerIdAndBlockedId(blockerId, blockedId)).thenReturn(Optional.of(block));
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
        when(blockRepository.findByBlockerIdAndBlockedId(blockerId, blockedId)).thenReturn(Optional.empty());

        assertThrows(BlockingDoesNotExist.class, () -> friendService.unblockUser(blockerId, blockedId));
    }

    @Test
    void getBlockedUsers_returnsCorrectData() {
        UUID userId = UUID.randomUUID();
        User user = new User();
        user.setUserId(userId);
        Block block = Block.builder().blockerId(userId).blockedId(UUID.randomUUID()).build();
        org.springframework.data.domain.Page<Block> page = new org.springframework.data.domain.PageImpl<>(List.of(block));
        when(blockRepository.findByBlockerId(eq(userId), any())).thenReturn(page);
        when(dtoConversionService.mapToBlockDTO(any())).thenReturn(new BlockDTO());

        org.springframework.data.domain.Page<BlockDTO> result = friendService.getBlockedUsers(userId, 0, 10, "createdAt", "asc");
        assertEquals(1, result.getTotalElements());
    }

    @Test
    void getFollowersCount_returnsCorrectCount() {
        UUID userId = UUID.randomUUID();
        User user = new User();
        user.setUserId(userId);
        when(userRepository.existsById(userId)).thenReturn(true);
        when(followRepository.countByFollowedId(userId)).thenReturn(5);
        assertEquals(5, friendService.getFollowersCount(userId));
    }

    @Test
    void getBlockedUsersCount_returnsCorrectCount() {
        UUID userId = UUID.randomUUID();
        User user = new User();
        user.setUserId(userId);
        when(blockRepository.countByBlockerId(userId)).thenReturn(3);
        assertEquals(3, friendService.getBlockedUsersCount(userId));
    }
}
