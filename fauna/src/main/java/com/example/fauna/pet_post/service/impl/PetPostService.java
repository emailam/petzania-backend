package com.example.fauna.pet_post.service;

import com.example.fauna.pet.model.exception.PetNotFound;
import com.example.fauna.pet_post.model.dto.CreatePetPostDTO;
import com.example.fauna.pet_post.model.dto.PetPostDTO;
import com.example.fauna.pet_post.model.dto.PetPostReactionUserDTO;
import com.example.fauna.pet_post.model.dto.UpdatePetPostDTO;
import com.example.fauna.pet_post.model.entity.PetPost;
import com.example.fauna.pet_post.model.entity.PetPostReaction;
import com.example.fauna.pet_post.model.exception.PostNotFound;
import com.example.fauna.pet_post.repository.PetPostReactionRepository;
import com.example.fauna.pet_post.repository.PetPostRepository;
import com.example.fauna.user.BlockingExist;
import com.example.fauna.user.UserAccessDenied;
import com.example.fauna.user.UserNotFound;
import com.example.fauna.pet.model.entity.Pet;
import com.example.fauna.user.User;
import com.example.fauna.social.BlockRepository;
import com.example.fauna.social.FollowRepository;
import com.example.fauna.pet.repository.PetRepository;
import com.example.fauna.user.UserRepository;
import com.example.fauna.user.IUserConversionService;
import com.example.fauna.notification.service.impl.NotificationPublisher;
import jakarta.transaction.Transactional;
import lombok.RequiredArgsConstructor;
import org.springframework.cache.annotation.CacheEvict;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.data.domain.*;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;

import static com.example.fauna._common.Constants.PET_POSTS_CACHE_NAME;
import static org.springframework.data.domain.Sort.Direction.DESC;

@Service
@RequiredArgsConstructor
@Transactional
public class PetPostService implements IPetPostService {

    private final UserRepository userRepository;
    private final PetRepository petRepository;
    private final PetPostRepository petPostRepository;
    private final BlockRepository blockRepository;
    private final FollowRepository followRepository;
    private final IUserConversionService dtoConversionService;
    private final NotificationPublisher notificationPublisher;
    private final PetPostReactionRepository petPostReactionRepository;

    @Override
    public PetPostDTO createPetPost(CreatePetPostDTO dto, UUID ownerId) {
        if (!userRepository.existsById(ownerId)) {
            throw new UserNotFound("User not found with id: " + ownerId);
        }

        Pet pet = petRepository.findById(dto.getPetId())
                .orElseThrow(() -> new PetNotFound("Pet not found with ID: " + dto.getPetId()));
        if (!pet.getUserId().equals(ownerId)) {
            throw new UserAccessDenied("You can only create posts for your own pets");
        }

        PetPost post = PetPost.builder()
                .ownerId(ownerId)
                .petId(pet.getPetId())
                .description(dto.getDescription())
                .latitude(dto.getLatitude() != null ? dto.getLatitude() : 0.0)
                .longitude(dto.getLongitude() != null ? dto.getLongitude() : 0.0)
                .build();

        post = petPostRepository.save(post);

        return toPetPostDTO(post, ownerId);
    }

    @Override
    public PetPostDTO getPetPostById(UUID petPostId, UUID viewerUserId) {
        PetPost petPost = findCachedPetPostById(petPostId);
        return toPetPostDTO(petPost, viewerUserId);
    }

    @Cacheable(value = PET_POSTS_CACHE_NAME, key = "#petPostId")
    private PetPost findCachedPetPostById(UUID petPostId) {
        return petPostRepository.findById(petPostId)
                .orElseThrow(() -> new PostNotFound("Pet post not found with id: " + petPostId));
    }

    @Override
    public PetPostDTO updatePetPost(UUID petPostId,
                                    UpdatePetPostDTO dto,
                                    UUID userId) {
        PetPost post = petPostRepository.findById(petPostId)
                .orElseThrow(() -> new PostNotFound("Pet post not found: " + petPostId));

        if (!post.getOwnerId().equals(userId)) {
            throw new UserAccessDenied("You can only update your own posts");
        }

        if (dto.getDescription() != null) {
            post.setDescription(dto.getDescription());
        }

        if (dto.getLatitude() != null) {
            post.setLatitude(dto.getLatitude());
        }

        if (dto.getLongitude() != null) {
            post.setLongitude(dto.getLongitude());
        }

        if (dto.getPostStatus() != null) {
            post.setPostStatus(dto.getPostStatus());
        }

        post.setUpdatedAt(Instant.now());
        return toPetPostDTO(post, userId);
    }

    @Override
    @CacheEvict(value = PET_POSTS_CACHE_NAME, key = "#postId")
    public void deletePetPostById(UUID postId, UUID userId) {
        PetPost post = petPostRepository.findById(postId)
                .orElseThrow(() -> new PostNotFound("Pet post not found: " + postId));

        if (!post.getOwnerId().equals(userId)) {
            throw new UserAccessDenied("You can only delete your own posts");
        }

        petPostRepository.deleteById(postId);
        notificationPublisher.sendPetPostDeleted(postId);
    }

    @Override
    @CacheEvict(value = PET_POSTS_CACHE_NAME, key = "#postId")
    public PetPostDTO toggleReact(UUID postId, UUID userId) {
        PetPost post = petPostRepository.findById(postId)
                .orElseThrow(() -> new PostNotFound("Pet post not found with ID: " + postId));

        User user = userRepository.findById(userId)
                .orElseThrow(() -> new UserNotFound("User not found with ID: " + userId));

        UUID ownerId = post.getOwnerId();

        if (blockRepository.existsByBlockerIdAndBlockedId(ownerId, userId) ||
                blockRepository.existsByBlockerIdAndBlockedId(userId, ownerId)) {
            throw new BlockingExist("Operation blocked due to existing block relationship");
        }

        Optional<PetPostReaction> activeReaction = petPostReactionRepository.findByPostIdAndUserId(postId, userId);
        if (activeReaction.isPresent()) {
            petPostReactionRepository.deleteById(activeReaction.get().getPetPostReactionId());
        } else if (petPostReactionRepository.existsByPostIdAndUserIdIncludingDeleted(postId, userId)) {
            petPostReactionRepository.restoreReaction(postId, userId);
            notificationPublisher.sendPetPostLikedNotification(ownerId, userId, postId, user.getUsername());
        } else {
            petPostReactionRepository.save(PetPostReaction.builder().postId(postId).userId(userId).build());
            notificationPublisher.sendPetPostLikedNotification(ownerId, userId, postId, user.getUsername());
        }

        post.setReacts((int) petPostReactionRepository.countByPostId(postId));
        return toPetPostDTO(post, userId);
    }

    @Override
    public Page<PetPostDTO> getAllPetPostsByUserId(UUID requesterUserId, UUID userId, int page, int size) {
        if (!userRepository.existsById(userId)) {
            throw new UserNotFound("User not found with ID: " + userId);
        }
        if (blockRepository.existsByBlockerIdAndBlockedId(requesterUserId, userId) ||
                blockRepository.existsByBlockerIdAndBlockedId(userId, requesterUserId)) {
            throw new BlockingExist("Operation blocked due to existing block relationship");
        }
        Pageable pageable = PageRequest.of(page, size, Sort.by(DESC, "createdAt"));
        Specification<PetPost> specByUser = (root, query, cb) ->
                cb.equal(root.get("ownerId"), userId);
        Page<PetPost> posts = petPostRepository.findAll(specByUser, pageable);
        return toPetPostPage(posts, requesterUserId);
    }

    @Override
    public Page<PetPostReactionUserDTO> getPostReactions(UUID postId, UUID viewerUserId, int page, int size) {
        if (!petPostRepository.existsById(postId)) {
            throw new PostNotFound("Pet post not found with ID: " + postId);
        }

        Page<PetPostReaction> reactions = petPostReactionRepository.findByPostIdForViewer(
                postId,
                viewerUserId,
                PageRequest.of(page, size)
        );

        List<UUID> userIds = reactions.getContent().stream()
                .map(PetPostReaction::getUserId)
                .toList();
        Set<UUID> followedUserIds = userIds.isEmpty()
                ? Set.of()
                : followRepository.findFollowedIdsAmong(viewerUserId, userIds);
        Map<UUID, User> usersById = userRepository.findAllById(userIds).stream()
                .collect(Collectors.toMap(User::getUserId, Function.identity()));

        return reactions.map(reaction -> {
            User user = usersById.get(reaction.getUserId());
            if (user == null) {
                throw new UserNotFound("User not found with ID: " + reaction.getUserId());
            }
            return dtoConversionService.mapToPetPostReactionUserDTO(
                    user,
                    followedUserIds.contains(user.getUserId())
            );
        });
    }

    private Page<PetPostDTO> toPetPostPage(Page<PetPost> posts, UUID viewerUserId) {
        List<UUID> postIds = posts.getContent().stream()
                .map(PetPost::getPostId)
                .toList();
        Set<UUID> reactedPostIds = postIds.isEmpty()
                ? Set.of()
                : petPostReactionRepository.findPostIdsReactedByUser(viewerUserId, postIds);
        return posts.map(post -> dtoConversionService.mapToPetPostDTO(
                post,
                reactedPostIds.contains(post.getPostId())
        ));
    }

    private PetPostDTO toPetPostDTO(PetPost post, UUID viewerUserId) {
        boolean reactedByMe = petPostReactionRepository.findByPostIdAndUserId(post.getPostId(), viewerUserId).isPresent();
        return dtoConversionService.mapToPetPostDTO(post, reactedByMe);
    }
}
