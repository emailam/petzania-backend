package com.example.fauna.social.service.impl;

import com.example.fauna._common.model.exception.InvalidOperation;
import com.example.fauna.social.model.dto.BlockDTO;
import com.example.fauna.social.model.dto.FollowDTO;
import com.example.fauna.social.model.entity.Block;
import com.example.fauna.social.model.entity.Follow;
import com.example.fauna.social.model.exception.FollowingAlreadyExists;
import com.example.fauna.social.model.exception.FollowingDoesNotExist;
import com.example.fauna.social.model.exception.SocialBlockingAlreadyExist;
import com.example.fauna.social.model.exception.SocialBlockingDoesNotExist;
import com.example.fauna.social.model.exception.SocialBlockingExist;
import com.example.fauna.partner.repository.PetMatchRepository;
import com.example.fauna.partner.service.impl.PartnerFeedCache;
import com.example.fauna.social.repository.BlockRepository;
import com.example.fauna.social.repository.FollowRepository;
import com.example.fauna.partner.repository.PetPartnerRequestRepository;
import com.example.fauna.social.service.contract.ISocialConversionService;
import com.example.fauna.social.util.BlockGuard;
import com.example.fauna.notification.service.impl.NotificationPublisher;
import com.example.fauna.user.model.entity.User;
import com.example.fauna.user.repository.UserRepository;
import com.example.fauna.user.service.contract.IUserService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.MockitoAnnotations;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doNothing;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class SocialServiceTest {

    @Mock
    private UserRepository userRepository;
    @Mock
    private BlockRepository blockRepository;
    @Mock
    private FollowRepository followRepository;
    @Mock
    private PetMatchRepository matchRepository;
    @Mock
    private PetPartnerRequestRepository partnerRequestRepository;
    @Mock
    private PartnerFeedCache partnerFeedCache;
    @Mock
    private BlockGuard blockGuard;
    @Mock
    private ISocialConversionService socialConversionService;
    @Mock
    private NotificationPublisher notificationPublisher;
    @Mock
    private IUserService userService;

    @InjectMocks
    private SocialService socialService;

    @BeforeEach
    void setUp() {
        MockitoAnnotations.openMocks(this);
    }

    private User userWithId(UUID id) {
        User user = new User();
        user.setUserId(id);
        return user;
    }

    @Test
    void followUser_success() {
        UUID followerId = UUID.randomUUID();
        UUID followedId = UUID.randomUUID();
        User follower = userWithId(followerId);
        User followed = userWithId(followedId);
        Follow follow = Follow.builder().followerId(followerId).followedId(followedId).build();

        when(userService.getUser(followerId)).thenReturn(follower);
        when(userService.getUser(followedId)).thenReturn(followed);
        doNothing().when(blockGuard).assertNotBlocked(any(), any());
        when(followRepository.existsByFollowerIdAndFollowedId(followerId, followedId)).thenReturn(false);
        when(followRepository.existsIncludingDeleted(followerId, followedId)).thenReturn(false);
        when(followRepository.save(any())).thenReturn(follow);
        when(socialConversionService.mapToFollowDTO(any())).thenReturn(new FollowDTO());

        FollowDTO result = socialService.followUser(followerId, followedId);

        assertNotNull(result);
        verify(followRepository, times(1)).save(any());
        verify(notificationPublisher, times(1))
                .sendNewFollowerNotification(followerId, followedId, follower.getUsername());
    }

    @Test
    void followUser_selfFollow_throws() {
        UUID userId = UUID.randomUUID();
        assertThrows(InvalidOperation.class, () -> socialService.followUser(userId, userId));
    }

    @Test
    void followUser_alreadyFollowing_throws() {
        UUID followerId = UUID.randomUUID();
        UUID followedId = UUID.randomUUID();

        when(userService.getUser(followerId)).thenReturn(userWithId(followerId));
        when(userService.getUser(followedId)).thenReturn(userWithId(followedId));
        doNothing().when(blockGuard).assertNotBlocked(any(), any());
        when(followRepository.existsByFollowerIdAndFollowedId(followerId, followedId)).thenReturn(true);

        assertThrows(FollowingAlreadyExists.class, () -> socialService.followUser(followerId, followedId));
    }

    @Test
    void followUser_blocked_throws() {
        UUID followerId = UUID.randomUUID();
        UUID followedId = UUID.randomUUID();

        when(userService.getUser(followerId)).thenReturn(userWithId(followerId));
        when(userService.getUser(followedId)).thenReturn(userWithId(followedId));
        doThrow(new SocialBlockingExist("blocked")).when(blockGuard).assertNotBlocked(any(), any());

        assertThrows(SocialBlockingExist.class, () -> socialService.followUser(followerId, followedId));
    }

    @Test
    void unfollowUser_success() {
        UUID followerId = UUID.randomUUID();
        UUID followedId = UUID.randomUUID();
        Follow follow = Follow.builder().followerId(followerId).followedId(followedId).build();

        when(followRepository.findByFollowerIdAndFollowedId(followerId, followedId)).thenReturn(Optional.of(follow));
        doNothing().when(followRepository).delete(follow);

        assertDoesNotThrow(() -> socialService.unfollowUser(followerId, followedId));
        verify(followRepository, times(1)).delete(follow);
    }

    @Test
    void unfollowUser_notFollowing_throws() {
        UUID followerId = UUID.randomUUID();
        UUID followedId = UUID.randomUUID();

        when(followRepository.findByFollowerIdAndFollowedId(followerId, followedId)).thenReturn(Optional.empty());

        assertThrows(FollowingDoesNotExist.class, () -> socialService.unfollowUser(followerId, followedId));
    }

    @Test
    void blockUser_success() {
        UUID blockerId = UUID.randomUUID();
        UUID blockedId = UUID.randomUUID();
        Block block = Block.builder().blockerId(blockerId).blockedId(blockedId).build();

        when(userService.getUser(blockerId)).thenReturn(userWithId(blockerId));
        when(userService.getUser(blockedId)).thenReturn(userWithId(blockedId));
        when(blockRepository.existsByBlockerIdAndBlockedId(blockerId, blockedId)).thenReturn(false);
        when(blockRepository.existsIncludingDeleted(blockerId, blockedId)).thenReturn(false);
        when(blockRepository.save(any())).thenReturn(block);
        when(socialConversionService.mapToBlockDTO(any())).thenReturn(new BlockDTO());

        BlockDTO result = socialService.blockUser(blockerId, blockedId);

        assertNotNull(result);
        verify(blockRepository, times(1)).save(any());
        verify(partnerRequestRepository).cancelPendingBetweenOwners(blockerId, blockedId);
        verify(matchRepository).endActiveMatchesBetweenOwners(eq(blockerId), eq(blockedId), any(Instant.class));
        verify(partnerFeedCache).evictAll();
    }

    @Test
    void blockUser_alreadyBlocked_throws() {
        UUID blockerId = UUID.randomUUID();
        UUID blockedId = UUID.randomUUID();

        when(userService.getUser(blockerId)).thenReturn(userWithId(blockerId));
        when(userService.getUser(blockedId)).thenReturn(userWithId(blockedId));
        when(blockRepository.existsByBlockerIdAndBlockedId(blockerId, blockedId)).thenReturn(true);

        assertThrows(SocialBlockingAlreadyExist.class, () -> socialService.blockUser(blockerId, blockedId));
    }

    @Test
    void unblockUser_success() {
        UUID blockerId = UUID.randomUUID();
        UUID blockedId = UUID.randomUUID();
        Block block = Block.builder().blockerId(blockerId).blockedId(blockedId).build();

        when(blockRepository.findByBlockerIdAndBlockedId(blockerId, blockedId)).thenReturn(Optional.of(block));
        doNothing().when(blockRepository).delete(block);

        assertDoesNotThrow(() -> socialService.unblockUser(blockerId, blockedId));
        verify(blockRepository, times(1)).delete(block);
        verify(partnerFeedCache).evictAll();
    }

    @Test
    void unblockUser_notBlocked_throws() {
        UUID blockerId = UUID.randomUUID();
        UUID blockedId = UUID.randomUUID();

        when(blockRepository.findByBlockerIdAndBlockedId(blockerId, blockedId)).thenReturn(Optional.empty());

        assertThrows(SocialBlockingDoesNotExist.class, () -> socialService.unblockUser(blockerId, blockedId));
    }

    @Test
    void getBlockedUsers_returnsCorrectData() {
        UUID userId = UUID.randomUUID();
        Block block = Block.builder().blockerId(userId).blockedId(UUID.randomUUID()).build();
        Page<Block> page = new PageImpl<>(List.of(block));

        when(blockRepository.findByBlockerId(eq(userId), any())).thenReturn(page);
        when(socialConversionService.mapToBlockDTO(any())).thenReturn(new BlockDTO());

        Page<BlockDTO> result = socialService.getBlockedUsers(userId, 0, 10, "createdAt", "asc");
        assertEquals(1, result.getTotalElements());
    }

    @Test
    void getFollowersCount_returnsCorrectCount() {
        UUID userId = UUID.randomUUID();
        when(userRepository.existsById(userId)).thenReturn(true);
        when(followRepository.countByFollowedId(userId)).thenReturn(5);
        assertEquals(5, socialService.getFollowersCount(userId));
    }

    @Test
    void getBlockedUsersCount_returnsCorrectCount() {
        UUID userId = UUID.randomUUID();
        when(blockRepository.countByBlockerId(userId)).thenReturn(3);
        assertEquals(3, socialService.getBlockedUsersCount(userId));
    }
}
