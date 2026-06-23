package com.example.fauna.service._impl.adoption_and_breeding;

import com.example.fauna.exception.petpost.PetPostInterestNotFound;
import com.example.fauna.model.dto.petpost.PetPostFilterDTO;
import com.example.fauna.exception.petpost.PetPostNotFound;
import com.example.fauna.exception.user.BlockingExist;
import com.example.fauna.exception.user.UserAccessDenied;
import com.example.fauna.exception.user.UserNotFound;
import com.example.fauna.model.dto.pet.UpdatePetDTO;
import com.example.fauna.model.dto.pet.PetDTO;
import com.example.fauna.model.dto.petpost.CreatePetPostDTO;
import com.example.fauna.model.dto.petpost.PetPostDTO;
import com.example.fauna.model.dto.petpost.UpdatePetPostDTO;
import com.example.fauna.model.entity.adoption_and_breeding.PetPost;
import com.example.fauna.model.entity.adoption_and_breeding.PetPostInterest;
import com.example.fauna.model.entity.adoption_and_breeding.PetPostInterestId;
import com.example.fauna.model.entity.user_management.Pet;
import com.example.fauna.model.entity.user_management.User;
import com.example.fauna.model.enumeration.InterestType;
import com.example.fauna.model.enumeration.PetPostType;
import com.example.fauna.repository.adoption_and_breeding.PetPostInterestRepository;
import com.example.fauna.repository.adoption_and_breeding.PetPostRepository;
import com.example.fauna.repository.friends_and_chats.BlockRepository;
import com.example.fauna.repository.user_management.UserRepository;
import com.example.fauna.service.IDTOConversionService;
import com.example.fauna.service.adoption_and_breeding.IPetPostService;
import com.example.fauna.util.PetPostSpecification;
import com.example.fauna.service._impl.notification.NotificationPublisher;
import jakarta.transaction.Transactional;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.cache.annotation.CacheEvict;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.data.domain.*;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.util.List;
import java.util.Set;
import java.util.UUID;

import static com.example.fauna.constant.Constants.PET_POSTS_CACHE_NAME;
import static com.example.fauna.model.enumeration.PetPostSortBy.REACTS;
import static org.springframework.data.domain.Sort.Direction.ASC;
import static org.springframework.data.domain.Sort.Direction.DESC;


@Service
@RequiredArgsConstructor
@Transactional
public class PetPostService implements IPetPostService {

    private final UserRepository userRepository;
    private final PetPostRepository petPostRepository;
    private final BlockRepository blockRepository;
    private final IDTOConversionService dtoConversionService;
    private final NotificationPublisher notificationPublisher;
    private final PetPostInterestRepository petPostInterestRepository;

    @Value("${post.expiration-days:30}")
    private long expirationDays;

    @Override
    public PetPostDTO createPetPost(CreatePetPostDTO dto, UUID ownerId) {
        User owner = userRepository.findById(ownerId)
                .orElseThrow(() -> new UserNotFound("User not found with id: " + ownerId));

        // Same ownership rule as PetController#createPet — pet belongs to authenticated owner.
        PetDTO petDto = dto.getPetDTO();
        petDto.setUserId(ownerId);

        PetPost post = PetPost.builder()
                .pet(dtoConversionService.mapToPet(petDto))
                .owner(owner)
                .description(dto.getDescription())
                .postType(dto.getPostType())
                .latitude(dto.getLatitude() != null ? dto.getLatitude() : 0.0)
                .longitude(dto.getLongitude() != null ? dto.getLongitude() : 0.0)
                .build();

        post = petPostRepository.save(post);

        return dtoConversionService.mapToPetPostDTO(post);
    }

    @Override
    @Cacheable(value = PET_POSTS_CACHE_NAME, key = "#petPostId")
    public PetPostDTO getPetPostById(UUID petPostId) {
        PetPost petPost = petPostRepository.findById(petPostId)
                .orElseThrow(() -> new PetPostNotFound("Pet post not found with id: " + petPostId));
        return dtoConversionService.mapToPetPostDTO(petPost);
    }

    @Override
    public PetPostDTO updatePetPost(UUID petPostId,
                                    UpdatePetPostDTO dto,
                                    UUID userId) {
        PetPost post = petPostRepository.findById(petPostId)
                .orElseThrow(() -> new PetPostNotFound("Pet post not found: " + petPostId));

        if (!post.getOwner().getUserId().equals(userId)) {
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

        UpdatePetDTO updatePetDTO = dto.getUpdatePetDTO();
        if (updatePetDTO != null) {
            Pet pet = post.getPet();
            if (updatePetDTO.getName() != null) pet.setName(updatePetDTO.getName());
            if (updatePetDTO.getDescription() != null) pet.setDescription(updatePetDTO.getDescription());
            if (updatePetDTO.getGender() != null) pet.setGender(updatePetDTO.getGender());
            if (updatePetDTO.getBreed() != null) pet.setBreed(updatePetDTO.getBreed());
            if (updatePetDTO.getSpecies() != null) pet.setSpecies(updatePetDTO.getSpecies());
            if (updatePetDTO.getMyVaccinesURLs() != null) pet.setMyVaccinesURLs(updatePetDTO.getMyVaccinesURLs());
            if (updatePetDTO.getMyPicturesURLs() != null) pet.setMyPicturesURLs(updatePetDTO.getMyPicturesURLs());
        }
        post.setUpdatedAt(Instant.now());
        return dtoConversionService.mapToPetPostDTO(post);
    }

    @Override
    public void deletePetPostById(UUID postId, UUID userId) {
        PetPost post = petPostRepository.findById(postId)
                .orElseThrow(() -> new PetPostNotFound("Pet post not found: " + postId));

        if (!post.getOwner().getUserId().equals(userId)) {
            throw new UserAccessDenied("You can only delete your own posts");
        }

        petPostRepository.deleteById(postId);
        notificationPublisher.sendPetPostDeleted(postId);
    }

    @Override
    @CacheEvict(value = PET_POSTS_CACHE_NAME, key = "#postId")
    public PetPostDTO toggleReact(UUID postId, UUID userId) {
        PetPost post = petPostRepository.findById(postId)
                .orElseThrow(() -> new PetPostNotFound("Pet post not found with ID: " + postId));

        User user = userRepository.findById(userId)
                .orElseThrow(() -> new UserNotFound("User not found with ID: " + userId));

        UUID ownerId = post.getOwner().getUserId();

        if (blockRepository.existsByBlocker_UserIdAndBlocked_UserId(ownerId, userId) ||
                blockRepository.existsByBlocker_UserIdAndBlocked_UserId(userId, ownerId)) {
            throw new BlockingExist("Operation blocked due to existing block relationship");
        }

        Set<User> reactedUsers = post.getReactedUsers();
        int reacts = post.getReacts();
        if (reactedUsers.contains(user)) {
            reactedUsers.remove(user);
            reacts--;
        } else {
            reactedUsers.add(user);
            notificationPublisher.sendPetPostLikedNotification(ownerId, userId, postId, user.getUsername());
            reacts++;
        }
        post.setReacts(reacts);
        return dtoConversionService.mapToPetPostDTO(post);
    }

    @Override
    public Page<PetPostDTO> getFilteredPosts(
            UUID userId,
            PetPostFilterDTO filter,
            int page,
            int size
    ) {
        if (!userRepository.existsById(userId)) {
            throw new UserNotFound("User not found with ID: " + userId);
        }

        Specification<PetPost> baseSpec = PetPostSpecification.withFilters(filter, expirationDays)
                .and(buildBlockSpec(userId));

        Sort.Direction dir = filter.isSortDesc() ? DESC : ASC;
        String field = filter.getSortBy() == REACTS ? "reacts" : "createdAt";
        return petPostRepository.findAll(baseSpec, PageRequest.of(page, size, Sort.by(dir, field)))
                .map(dtoConversionService::mapToPetPostDTO);
    }

    @Override
    public void markInterest(UUID postId, UUID userId, InterestType interestType) {
        User user = userRepository.findById(userId)
                .orElseThrow(() -> new UserNotFound("User not found with ID: " + userId));
        PetPost post = petPostRepository.findById(postId)
                .orElseThrow(() -> new PetPostNotFound("Pet post not found with ID: " + postId));
        PetPostInterestId interestId = new PetPostInterestId(userId, postId);
        PetPostInterest interest = petPostInterestRepository.findById(interestId)
                .orElse(PetPostInterest.builder().id(interestId).user(user).post(post).build());
        interest.setInterestType(interestType);
        petPostInterestRepository.save(interest);
    }

    @Override
    public void removeInterest(UUID postId, UUID userId) {
        if (!userRepository.existsById(userId)) {
            throw new UserNotFound("User not found with ID: " + userId);
        }
        if (!petPostRepository.existsById(postId)) {
            throw new PetPostNotFound("Pet post not found with ID: " + postId);
        }
        // throw exception if interest does not exist
        PetPostInterestId interestId = new PetPostInterestId(userId, postId);
        if (!petPostInterestRepository.existsById(interestId)) {
            throw new PetPostInterestNotFound("Pet post interest not found with ID: " + interestId);
        }
        petPostInterestRepository.deleteById(interestId);
    }

    private Specification<PetPost> buildBlockSpec(UUID userId) {
        // users I have blocked
        List<UUID> usersBlockedByMe = blockRepository.findByBlockerUserId(userId)
                .stream()
                .map(b -> b.getBlocked().getUserId())
                .toList();

        // users who have blocked me
        List<UUID> usersBlockingMe = blockRepository.findByBlockedUserId(userId)
                .stream()
                .map(b -> b.getBlocker().getUserId())
                .toList();

        Specification<PetPost> blockSpec = (root, query, cb) -> cb.conjunction();

        if (!usersBlockedByMe.isEmpty()) {
            blockSpec = blockSpec.and((root, query, cb) ->
                    cb.not(root.get("owner").get("userId").in(usersBlockedByMe))
            );
        }
        if (!usersBlockingMe.isEmpty()) {
            blockSpec = blockSpec.and((root, query, cb) ->
                    cb.not(root.get("owner").get("userId").in(usersBlockingMe))
            );
        }

        return blockSpec;
    }

    @Override
    public Page<PetPostDTO> getAllPetPostsByUserId(UUID requesterUserId, UUID userId, int page, int size) {
        if (!userRepository.existsById(userId)) {
            throw new UserNotFound("User not found with ID: " + userId);
        }
        if (blockRepository.existsByBlocker_UserIdAndBlocked_UserId(requesterUserId, userId) ||
                blockRepository.existsByBlocker_UserIdAndBlocked_UserId(userId, requesterUserId)) {
            throw new BlockingExist("Operation blocked due to existing block relationship");
        }
        Pageable pageable = PageRequest.of(page, size, Sort.by(DESC, "createdAt"));
        Specification<PetPost> specByUser = (root, query, cb) ->
                cb.equal(root.get("owner").get("userId"), userId);
        Page<PetPost> posts = petPostRepository.findAll(specByUser, pageable);
        return posts.map(dtoConversionService::mapToPetPostDTO);
    }
}
