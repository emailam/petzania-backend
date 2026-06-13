package com.example.fauna.service._impl.friends_and_chats;

import com.example.fauna.exception.user.*;
import com.example.fauna.model.dto.friend.BlockDTO;
import com.example.fauna.model.dto.friend.FollowDTO;
import com.example.fauna.model.entity.friends_and_chats.Block;
import com.example.fauna.model.entity.friends_and_chats.Follow;
import com.example.fauna.model.entity.user_management.User;
import com.example.fauna.model.event.BlockEvent;
import com.example.fauna.model.event.FollowEvent;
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

import java.sql.Timestamp;
import java.util.Optional;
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

    public void validateBlockRelationship(User user1, User user2) {
        if (blockRepository.existsByBlockerAndBlocked(user1, user2) ||
                blockRepository.existsByBlockerAndBlocked(user2, user1)) {
            throw new BlockingExist("Operation blocked due to existing block relationship");
        }
    }

    public User getUser(UUID userId) {
        return userRepository.findById(userId)
                .orElseThrow(() -> new UserNotFound("User not found with ID: " + userId));
    }

    public FollowEvent getFollowEvent(Follow follow) {
        return FollowEvent.builder()
                .followId(follow.getId())
                .followerId(follow.getFollower().getUserId())
                .followedId(follow.getFollowed().getUserId())
                .createdAt(follow.getCreatedAt())
                .build();
    }

    @Override
    public boolean isFollowingExists(UUID follower, UUID followed) {
        User userFollower = getUser(follower);
        User userFollowed = getUser(followed);

        return followRepository.existsByFollowerAndFollowed(userFollower, userFollowed);
    }

    private void validateExistingFollow(User follower, User followed) {
        if (followRepository.existsByFollowerAndFollowed(follower, followed)) {
            throw new FollowingAlreadyExists("Already following this user");
        }
    }

    private void cleanupRelationships(User blocker, User blocked) {
        Optional<Follow> follow1 = followRepository.findByFollowerAndFollowed(blocker, blocked);
        if (follow1.isPresent()) {
            followRepository.deleteByFollowerAndFollowed(blocker, blocked);
        }

        Optional<Follow> follow2 = followRepository.findByFollowerAndFollowed(blocked, blocker);
        if (follow2.isPresent()) {
            followRepository.deleteByFollowerAndFollowed(blocked, blocker);
        }
    }

    @Override
    public boolean isBlockingExists(UUID userId1, UUID userId2) {
        User user1 = getUser(userId1);
        User user2 = getUser(userId2);
        return blockRepository.existsByBlockerAndBlocked(user1, user2) ||
                blockRepository.existsByBlockerAndBlocked(user2, user1);
    }

    @Override
    public Page<FollowDTO> getFollowing(UUID userId, int page, int size, String sortBy, String direction) {
        Sort sort = direction.equalsIgnoreCase("desc") ? Sort.by(sortBy).descending() : Sort.by(sortBy).ascending();
        Pageable pageable = PageRequest.of(page, size, sort);
        User follower = getUser(userId);
        return followRepository.findFollowsByFollower(follower, pageable).map(dtoConversionService::mapToFollowDTO);
    }

    @Override
    public Page<FollowDTO> getFollowers(UUID userId, int page, int size, String sortBy, String direction) {
        Sort sort = direction.equalsIgnoreCase("desc") ? Sort.by(sortBy).descending() : Sort.by(sortBy).ascending();
        Pageable pageable = PageRequest.of(page, size, sort);
        User followed = getUser(userId);
        return followRepository.findFollowsByFollowed(followed, pageable).map(dtoConversionService::mapToFollowDTO);
    }

    @Override
    public Page<BlockDTO> getBlockedUsers(UUID userId, int page, int size, String sortBy, String direction) {
        Sort sort = direction.equalsIgnoreCase("desc") ? Sort.by(sortBy).descending() : Sort.by(sortBy).ascending();
        Pageable pageable = PageRequest.of(page, size, sort);
        User blocker = getUser(userId);
        return blockRepository.findBlocksByBlocker(blocker, pageable).map(dtoConversionService::mapToBlockDTO);
    }

    @Override
    public FollowDTO followUser(UUID followerId, UUID followedId) {
        validateSelfOperation(followerId, followedId);
        User follower = getUser(followerId);
        User followed = getUser(followedId);

        validateBlockRelationship(follower, followed);
        validateExistingFollow(follower, followed);

        Follow follow = Follow.builder()
                .follower(follower)
                .followed(followed)
                .createdAt(new Timestamp(System.currentTimeMillis()))
                .build();

        Follow newFollow = followRepository.save(follow);
        notificationPublisher.sendNewFollowerNotification(followerId, followedId, newFollow.getId(), follower.getUsername());
        return dtoConversionService.mapToFollowDTO(newFollow);
    }

    @Override
    public void unfollowUser(UUID followerId, UUID followedId) {
        Follow follow = followRepository.findByFollowerAndFollowed(
                getUser(followerId),
                getUser(followedId)).orElseThrow(() -> new FollowingDoesNotExist("User with ID: " + followerId + " " + "is not following the User with ID: " + followedId));
        followRepository.delete(follow);
    }

    @Override
    public BlockDTO blockUser(UUID blockerId, UUID blockedId) {
        validateSelfOperation(blockerId, blockedId);
        User blocker = getUser(blockerId);
        User blocked = getUser(blockedId);

        if (blockRepository.existsByBlockerAndBlocked(blocker, blocked)) {
            throw new BlockingAlreadyExist("Blocking Already Exist");
        }
        cleanupRelationships(blocker, blocked);
        Block block = Block.builder()
                .blocker(blocker)
                .blocked(blocked)
                .createdAt(new Timestamp(System.currentTimeMillis()))
                .build();

        BlockDTO blockDTO = dtoConversionService.mapToBlockDTO(blockRepository.save(block));

        BlockEvent blockEvent = new BlockEvent();
        blockEvent.setBlockId(block.getBlockId());
        blockEvent.setBlockerId(blockerId);
        blockEvent.setBlockedId(blockedId);
        blockEvent.setCreatedAt(block.getCreatedAt());

        return blockDTO;
    }

    @Override
    public void unblockUser(UUID blockerId, UUID blockedId) {
        Block block = blockRepository.findByBlockerAndBlocked(
                        getUser(blockerId),
                        getUser(blockedId))
                .orElseThrow(() -> new BlockingDoesNotExist("Block relationship not found"));

        BlockEvent blockEvent = BlockEvent.builder()
                .blockId(block.getBlockId())
                .blockedId(blockedId)
                .blockerId(blockerId)
                .createdAt(block.getCreatedAt())
                .build();
        blockRepository.delete(block);
    }

    @Override
    public int getFollowingCount(UUID userId) {
        User user = getUser(userId);
        return followRepository.countByFollower(user);
    }

    @Override
    public int getFollowersCount(UUID userId) {
        User user = getUser(userId);
        return followRepository.countByFollowed(user);
    }

    @Override
    public int getBlockedUsersCount(UUID userId) {
        User user = getUser(userId);
        return blockRepository.countByBlocker(user);
    }
}
