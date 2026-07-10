package com.example.fauna.service._impl.friends_and_chats;

import com.example.fauna.exception.user.*;
import com.example.fauna.model.dto.friend.BlockDTO;
import com.example.fauna.model.dto.friend.FollowDTO;
import com.example.fauna.model.entity.friends_and_chats.Block;
import com.example.fauna.model.entity.friends_and_chats.Follow;
import com.example.fauna.model.entity.user_management.User;
import com.example.fauna.repository.friends_and_chats.BlockRepository;
import com.example.fauna.repository.friends_and_chats.FollowRepository;
import com.example.fauna.repository.user_management.UserRepository;
import com.example.fauna.service.IDTOConversionService;
import com.example.fauna.service.friends_and_chats.IFriendService;
import com.example.fauna.service._impl.notification.NotificationPublisher;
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
public class FriendService implements IFriendService {
    private final UserRepository userRepository;
    private final BlockRepository blockRepository;
    private final FollowRepository followRepository;
    private final IDTOConversionService dtoConversionService;
    private final NotificationPublisher notificationPublisher;

    public void validateSelfOperation(UUID senderId, UUID receiverId) {
        if (senderId.equals(receiverId)) {
            throw new InvalidOperation("Cannot perform this action on yourself");
        }
    }

    public void validateBlockRelationship(UUID userId1, UUID userId2) {
        if (blockRepository.existsByBlockerIdAndBlockedId(userId1, userId2) ||
                blockRepository.existsByBlockerIdAndBlockedId(userId2, userId1)) {
            throw new BlockingExist("Operation blocked due to existing block relationship");
        }
    }

    public User getUser(UUID userId) {
        return userRepository.findById(userId)
                .orElseThrow(() -> new UserNotFound("User not found with ID: " + userId));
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
    }

    @Override
    public boolean isBlockingExists(UUID userId1, UUID userId2) {
        return blockRepository.existsByBlockerIdAndBlockedId(userId1, userId2) ||
                blockRepository.existsByBlockerIdAndBlockedId(userId2, userId1);
    }

    @Override
    public Page<FollowDTO> getFollowing(UUID userId, int page, int size, String sortBy, String direction) {
        Sort sort = direction.equalsIgnoreCase("desc") ? Sort.by(sortBy).descending() : Sort.by(sortBy).ascending();
        Pageable pageable = PageRequest.of(page, size, sort);
        if (!userRepository.existsById(userId)) {
            throw new UserNotFound("User not found with ID: " + userId);
        }
        return followRepository.findByFollowerId(userId, pageable).map(dtoConversionService::mapToFollowDTO);
    }

    @Override
    public Page<FollowDTO> getFollowers(UUID userId, int page, int size, String sortBy, String direction) {
        Sort sort = direction.equalsIgnoreCase("desc") ? Sort.by(sortBy).descending() : Sort.by(sortBy).ascending();
        Pageable pageable = PageRequest.of(page, size, sort);
        if (!userRepository.existsById(userId)) {
            throw new UserNotFound("User not found with ID: " + userId);
        }
        return followRepository.findByFollowedId(userId, pageable).map(dtoConversionService::mapToFollowDTO);
    }

    @Override
    public Page<BlockDTO> getBlockedUsers(UUID userId, int page, int size, String sortBy, String direction) {
        Sort sort = direction.equalsIgnoreCase("desc") ? Sort.by(sortBy).descending() : Sort.by(sortBy).ascending();
        Pageable pageable = PageRequest.of(page, size, sort);
        return blockRepository.findByBlockerId(userId, pageable).map(dtoConversionService::mapToBlockDTO);
    }

    @Override
    public FollowDTO followUser(UUID followerId, UUID followedId) {
        validateSelfOperation(followerId, followedId);
        User follower = getUser(followerId);
        getUser(followedId);

        validateBlockRelationship(followerId, followedId);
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

        notificationPublisher.sendNewFollowerNotification(followerId, followedId, newFollow.getId(), follower.getUsername());
        return dtoConversionService.mapToFollowDTO(newFollow);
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
        getUser(blockerId);
        getUser(blockedId);

        if (blockRepository.existsByBlockerIdAndBlockedId(blockerId, blockedId)) {
            throw new BlockingAlreadyExist("Blocking Already Exist");
        }
        cleanupRelationships(blockerId, blockedId);

        Block block;
        if (blockRepository.existsIncludingDeleted(blockerId, blockedId)) {
            blockRepository.restore(blockerId, blockedId);
            block = blockRepository.findByBlockerIdAndBlockedId(blockerId, blockedId)
                    .orElseThrow(() -> new BlockingDoesNotExist("Block could not be restored"));
            block.setCreatedAt(Instant.now());
        } else {
            block = blockRepository.save(Block.builder()
                    .blockerId(blockerId)
                    .blockedId(blockedId)
                    .createdAt(Instant.now())
                    .build());
        }

        BlockDTO blockDTO = dtoConversionService.mapToBlockDTO(block);

        return blockDTO;
    }

    @Override
    public void unblockUser(UUID blockerId, UUID blockedId) {
        Block block = blockRepository.findByBlockerIdAndBlockedId(blockerId, blockedId)
                .orElseThrow(() -> new BlockingDoesNotExist("Block relationship not found"));

        blockRepository.delete(block);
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
