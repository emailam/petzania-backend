package com.example.fauna.social.service.impl;

import com.example.fauna._common.model.exception.InvalidOperation;
import com.example.fauna.social.model.entity.Block;
import com.example.fauna.social.model.dto.BlockDTO;
import com.example.fauna.social.model.entity.Follow;
import com.example.fauna.social.model.dto.FollowDTO;
import com.example.fauna.social.model.exception.*;
import com.example.fauna.partner.repository.PetMatchRepository;
import com.example.fauna.partner.repository.PetPartnerRequestRepository;
import com.example.fauna.partner.service.impl.PartnerFeedCache;
import com.example.fauna.social.repository.BlockRepository;
import com.example.fauna.social.repository.FollowRepository;
import com.example.fauna.social.service.contract.ISocialConversionService;
import com.example.fauna.social.service.contract.ISocialService;
import com.example.fauna.social.util.BlockGuard;
import com.example.fauna.notification.service.impl.NotificationPublisher;
import com.example.fauna.user.model.entity.User;
import com.example.fauna.user.model.exception.UserNotFound;
import com.example.fauna.user.repository.UserRepository;
import com.example.fauna.user.service.contract.IUserService;
import jakarta.transaction.Transactional;
import lombok.AllArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.util.UUID;

@Service
@AllArgsConstructor
@Transactional
public class SocialService implements ISocialService {
    private final UserRepository userRepository;
    private final BlockRepository blockRepository;
    private final FollowRepository followRepository;
    private final PetMatchRepository matchRepository;
    private final PetPartnerRequestRepository partnerRequestRepository;
    private final PartnerFeedCache partnerFeedCache;
    private final BlockGuard blockGuard;
    private final ISocialConversionService socialConversionService;
    private final NotificationPublisher notificationPublisher;
    private final IUserService userService;

    private void validateSelfOperation(UUID senderId, UUID receiverId) {
        if (senderId.equals(receiverId)) {
            throw new InvalidOperation("Cannot perform this action on yourself");
        }
    }

    @Override
    public boolean isFollowingExists(UUID followerId, UUID followedId) {
        if (!userRepository.existsById(followerId) || !userRepository.existsById(followedId)) {
            return false;
        }
        return followRepository.existsByFollowerIdAndFollowedId(followerId, followedId);
    }

    private void validateExistingFollow(UUID followerId, UUID followedId) {
        if (followRepository.existsByFollowerIdAndFollowedId(followerId, followedId)) {
            throw new FollowingAlreadyExists("Already following this user");
        }
    }

    private void cleanupRelationships(UUID blockerId, UUID blockedId) {
        if (followRepository.existsByFollowerIdAndFollowedId(blockerId, blockedId)) {
            followRepository.deleteByFollowerIdAndFollowedId(blockerId, blockedId);
        }
        if (followRepository.existsByFollowerIdAndFollowedId(blockedId, blockerId)) {
            followRepository.deleteByFollowerIdAndFollowedId(blockedId, blockerId);
        }
        partnerRequestRepository.cancelPendingBetweenOwners(blockerId, blockedId);
        matchRepository.endActiveMatchesBetweenOwners(blockerId, blockedId, Instant.now());
        partnerFeedCache.evictAll();
    }

    @Override
    public Page<FollowDTO> getFollowing(UUID userId, int page, int size, String sortBy, String direction) {
        Sort sort = direction.equalsIgnoreCase("desc") ? Sort.by(sortBy).descending() : Sort.by(sortBy).ascending();
        Pageable pageable = PageRequest.of(page, size, sort);
        if (!userRepository.existsById(userId)) {
            throw new UserNotFound("User not found with ID: " + userId);
        }
        return followRepository.findByFollowerId(userId, pageable).map(socialConversionService::mapToFollowDTO);
    }

    @Override
    public Page<FollowDTO> getFollowers(UUID userId, int page, int size, String sortBy, String direction) {
        Sort sort = direction.equalsIgnoreCase("desc") ? Sort.by(sortBy).descending() : Sort.by(sortBy).ascending();
        Pageable pageable = PageRequest.of(page, size, sort);
        if (!userRepository.existsById(userId)) {
            throw new UserNotFound("User not found with ID: " + userId);
        }
        return followRepository.findByFollowedId(userId, pageable).map(socialConversionService::mapToFollowDTO);
    }

    @Override
    public Page<BlockDTO> getBlockedUsers(UUID userId, int page, int size, String sortBy, String direction) {
        Sort sort = direction.equalsIgnoreCase("desc") ? Sort.by(sortBy).descending() : Sort.by(sortBy).ascending();
        Pageable pageable = PageRequest.of(page, size, sort);
        return blockRepository.findByBlockerId(userId, pageable).map(socialConversionService::mapToBlockDTO);
    }

    @Override
    public FollowDTO followUser(UUID followerId, UUID followedId) {
        validateSelfOperation(followerId, followedId);
        User follower = userService.getUser(followerId);
        userService.getUser(followedId);

        blockGuard.assertNotBlocked(followerId, followedId);
        validateExistingFollow(followerId, followedId);

        Follow newFollow;
        if (followRepository.existsIncludingDeleted(followerId, followedId)) {
            followRepository.restore(followerId, followedId);
            newFollow = followRepository.findByFollowerIdAndFollowedId(followerId, followedId)
                    .orElseThrow(() -> new FollowingDoesNotExist("Follow could not be restored"));
            newFollow.setCreatedAt(Instant.now());
        } else {
            newFollow = followRepository.save(Follow.builder()
                    .followerId(followerId)
                    .followedId(followedId)
                    .createdAt(Instant.now())
                    .build());
        }

        notificationPublisher.sendNewFollowerNotification(followerId, followedId, follower.getUsername());
        return socialConversionService.mapToFollowDTO(newFollow);
    }

    @Override
    public void unfollowUser(UUID followerId, UUID followedId) {
        Follow follow = followRepository.findByFollowerIdAndFollowedId(followerId, followedId)
                .orElseThrow(() -> new FollowingDoesNotExist("User with ID: " + followerId + " " + "is not following the User with ID: " + followedId));
        followRepository.delete(follow);
    }

    @Override
    public BlockDTO blockUser(UUID blockerId, UUID blockedId) {
        validateSelfOperation(blockerId, blockedId);
        userService.getUser(blockerId);
        userService.getUser(blockedId);

        if (blockRepository.existsByBlockerIdAndBlockedId(blockerId, blockedId)) {
            throw new SocialBlockingAlreadyExist("Blocking Already Exist");
        }
        cleanupRelationships(blockerId, blockedId);

        Block block;
        if (blockRepository.existsIncludingDeleted(blockerId, blockedId)) {
            blockRepository.restore(blockerId, blockedId);
            block = blockRepository.findByBlockerIdAndBlockedId(blockerId, blockedId)
                    .orElseThrow(() -> new SocialBlockingDoesNotExist("Block could not be restored"));
            block.setCreatedAt(Instant.now());
        } else {
            block = blockRepository.save(Block.builder()
                    .blockerId(blockerId)
                    .blockedId(blockedId)
                    .createdAt(Instant.now())
                    .build());
        }

        return socialConversionService.mapToBlockDTO(block);
    }

    @Override
    public void unblockUser(UUID blockerId, UUID blockedId) {
        Block block = blockRepository.findByBlockerIdAndBlockedId(blockerId, blockedId)
                .orElseThrow(() -> new SocialBlockingDoesNotExist("Block relationship not found"));

        blockRepository.delete(block);
        partnerFeedCache.evictAll();
    }

    @Override
    public int getFollowingCount(UUID userId) {
        if (!userRepository.existsById(userId)) {
            throw new UserNotFound("User not found with ID: " + userId);
        }
        return followRepository.countByFollowerId(userId);
    }

    @Override
    public int getFollowersCount(UUID userId) {
        if (!userRepository.existsById(userId)) {
            throw new UserNotFound("User not found with ID: " + userId);
        }
        return followRepository.countByFollowedId(userId);
    }

    @Override
    public int getBlockedUsersCount(UUID userId) {
        return blockRepository.countByBlockerId(userId);
    }
}
