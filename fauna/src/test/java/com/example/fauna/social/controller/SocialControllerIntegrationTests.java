package com.example.fauna.social.controller;

import com.example.fauna.cloud.model.entity.Media;
import com.example.fauna.cloud.model.enums.MediaPurpose;
import com.example.fauna.cloud.repository.MediaRepository;
import com.example.fauna.partner.model.entity.PetMatch;
import com.example.fauna.partner.repository.PetMatchRepository;
import com.example.fauna.pet.model.entity.Pet;
import com.example.fauna.pet.model.enums.Gender;
import com.example.fauna.pet.model.enums.PetSpecies;
import com.example.fauna.pet.service.contract.IPetService;
import com.example.fauna.social.repository.BlockRepository;
import com.example.fauna.social.repository.FollowRepository;
import com.example.fauna.social.service.contract.ISocialService;
import com.example.fauna.support.IntegrationTestBase;
import com.example.fauna.support.TestDataUtil;
import com.example.fauna.user.model.entity.User;
import com.example.fauna.user.model.misc.UserPrincipal;
import com.example.fauna.user.repository.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.cache.Cache;
import org.springframework.cache.CacheManager;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;

import java.time.Instant;
import java.util.UUID;

import static com.example.fauna._common.constant.CommonConstants.PARTNER_FEED_CACHE_NAME;
import static org.hamcrest.collection.IsCollectionWithSize.hasSize;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@AutoConfigureMockMvc(addFilters = false)
public class SocialControllerIntegrationTests extends IntegrationTestBase {

    @Autowired
    private UserRepository userRepository;
    @Autowired
    private BlockRepository blockRepository;
    @Autowired
    private FollowRepository followRepository;
    @Autowired
    private ISocialService friendService;
    @Autowired
    private MediaRepository mediaRepository;
    @Autowired
    private IPetService petService;
    @Autowired
    private PetMatchRepository matchRepository;
    @Autowired
    private CacheManager cacheManager;

    private User userA;
    private User userB;
    private User userC;
    private User userD;

    @BeforeEach
    void setup() {
        userA = userRepository.save(TestDataUtil.createTestUser("userA"));
        userB = userRepository.save(TestDataUtil.createTestUser("userB"));
        userC = userRepository.save(TestDataUtil.createTestUser("userC"));
        userD = userRepository.save(TestDataUtil.createTestUser("userD"));

        authAs(userA);
    }

    private void authAs(User user) {
        UserPrincipal userPrincipal = new UserPrincipal(user);
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(
                        userPrincipal,
                        null,
                        userPrincipal.getAuthorities()
                )
        );
    }

    private void createFollows(User follower, User... followedUsers) {
        for (User followed : followedUsers) {
            friendService.followUser(follower.getUserId(), followed.getUserId());
        }
    }

    private void createBlocks(User blocker, User... blockedUsers) {
        for (User blocked : blockedUsers) {
            friendService.blockUser(blocker.getUserId(), blocked.getUserId());
        }
    }

    private Media attachProfilePicture(User user) {
        Media media = mediaRepository.save(Media.builder()
                .userId(user.getUserId())
                .key("profile_picture/" + UUID.randomUUID() + ".jpg")
                .type("image/jpeg")
                .format("jpg")
                .purpose(MediaPurpose.PROFILE_PICTURE)
                .fileSizeBytes(1024)
                .uploadedAt(Instant.now())
                .build());
        user.setProfilePictureMediaId(media.getMediaId());
        userRepository.save(user);
        return media;
    }

    private Pet createPet(User owner, String name, Gender gender) {
        return petService.savePet(TestDataUtil.createTestPet(
                owner.getUserId(), name, PetSpecies.DOG, gender, 24));
    }

    private PetMatch createMatch(Pet first, Pet second) {
        UUID petAId = first.getPetId().compareTo(second.getPetId()) <= 0
                ? first.getPetId() : second.getPetId();
        UUID petBId = first.getPetId().compareTo(second.getPetId()) <= 0
                ? second.getPetId() : first.getPetId();
        return matchRepository.save(PetMatch.builder().petAId(petAId).petBId(petBId).build());
    }

    @Test
    void checkIsFollowingExists_ShouldSuccess() throws Exception {
        mockMvc.perform(post("/api/friends/follow/{userId}", userB.getUserId()))
                .andExpect(status().isCreated());

        mockMvc.perform(get("/api/friends/is-following/{id}", userB.getUserId()))
                .andExpect(status().isOk())
                .andExpect(content().string("true"));
    }

    @Test
    void checkIsFollowingExists_ShouldFail() throws Exception {
        mockMvc.perform(post("/api/friends/follow/{userId}", userB.getUserId()))
                .andExpect(status().isCreated());

        mockMvc.perform(put("/api/friends/unfollow/{userId}", userB.getUserId()))
                .andExpect(status().isNoContent());

        mockMvc.perform(get("/api/friends/is-following/{id}", userB.getUserId()))
                .andExpect(status().isOk())
                .andExpect(content().string("false"));
    }

    @Test
    void blockUser_Success() throws Exception {
        mockMvc.perform(post("/api/friends/block/{userId}", userB.getUserId()))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.blocker.userId").value(userA.getUserId().toString()))
                .andExpect(jsonPath("$.blocked.userId").value(userB.getUserId().toString()));

        assertTrue(blockRepository.existsByBlockerIdAndBlockedId(userA.getUserId(), userB.getUserId()));
    }

    @Test
    void blockUser_WhenAlreadyBlocked_ShouldFail() throws Exception {
        mockMvc.perform(post("/api/friends/block/{userId}", userB.getUserId()))
                .andExpect(status().isCreated());

        mockMvc.perform(post("/api/friends/block/{userId}", userB.getUserId()))
                .andExpect(status().isConflict());
    }

    @Test
    void blockSelf_ShouldFail() throws Exception {
        mockMvc.perform(post("/api/friends/block/{userId}", userA.getUserId()))
                .andExpect(status().isBadRequest());
    }

    @Test
    void blockUser_WhenFollowing_ShouldCleanupFollows() throws Exception {
        friendService.followUser(userA.getUserId(), userB.getUserId());
        friendService.followUser(userB.getUserId(), userA.getUserId());

        mockMvc.perform(post("/api/friends/block/{userId}", userB.getUserId()))
                .andExpect(status().isCreated());

        assertFalse(followRepository.existsByFollowerIdAndFollowedId(userA.getUserId(), userB.getUserId()));
        assertFalse(followRepository.existsByFollowerIdAndFollowedId(userB.getUserId(), userA.getUserId()));
        assertTrue(blockRepository.existsByBlockerIdAndBlockedId(userA.getUserId(), userB.getUserId()));
    }

    @Test
    void followUser_Success() throws Exception {
        Media profilePicture = attachProfilePicture(userB);

        mockMvc.perform(post("/api/friends/follow/{userId}", userB.getUserId()))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.follower.userId").value(userA.getUserId().toString()))
                .andExpect(jsonPath("$.follower.name").value(userA.getName()))
                .andExpect(jsonPath("$.follower.email").doesNotExist())
                .andExpect(jsonPath("$.followed.userId").value(userB.getUserId().toString()))
                .andExpect(jsonPath("$.followed.name").value(userB.getName()))
                .andExpect(jsonPath("$.followed.profilePictureURL")
                        .value("https://cdn.test/" + profilePicture.getKey()))
                .andExpect(jsonPath("$.followed.email").doesNotExist());

        assertTrue(followRepository.existsByFollowerIdAndFollowedId(userA.getUserId(), userB.getUserId()));
    }

    @Test
    void followUser_WhenBlocked_ShouldFail() throws Exception {
        blockRepository.save(TestDataUtil.block(userB.getUserId(), userA.getUserId()));

        mockMvc.perform(post("/api/friends/follow/{userId}", userB.getUserId()))
                .andExpect(status().isForbidden());
    }

    @Test
    void followUser_WhenAlreadyFollowing_ShouldFail() throws Exception {
        mockMvc.perform(post("/api/friends/follow/{userId}", userB.getUserId()))
                .andExpect(status().isCreated());

        mockMvc.perform(post("/api/friends/follow/{userId}", userB.getUserId()))
                .andExpect(status().isConflict());
    }

    @Test
    void followAndBlock_WhenTargetDoesNotExist_ReturnNotFound() throws Exception {
        UUID missingUserId = UUID.randomUUID();

        mockMvc.perform(post("/api/friends/follow/{userId}", missingUserId))
                .andExpect(status().isNotFound());

        mockMvc.perform(post("/api/friends/block/{userId}", missingUserId))
                .andExpect(status().isNotFound());
    }

    @Test
    void unfollowUser_Success() throws Exception {
        friendService.followUser(userA.getUserId(), userB.getUserId());

        mockMvc.perform(put("/api/friends/unfollow/{userId}", userB.getUserId()))
                .andExpect(status().isNoContent())
                .andExpect(content().string(""));

        assertFalse(followRepository.existsByFollowerIdAndFollowedId(userA.getUserId(), userB.getUserId()));
    }

    @Test
    void unblockUser_SuccessReturnsEmptyNoContent() throws Exception {
        friendService.blockUser(userA.getUserId(), userB.getUserId());
        Cache partnerFeedCache = cacheManager.getCache(PARTNER_FEED_CACHE_NAME);
        assertNotNull(partnerFeedCache);
        partnerFeedCache.put("social-unblock-sentinel", "cached");

        mockMvc.perform(put("/api/friends/unblock/{userId}", userB.getUserId()))
                .andExpect(status().isNoContent())
                .andExpect(content().string(""));

        assertFalse(blockRepository.existsByBlockerIdAndBlockedId(userA.getUserId(), userB.getUserId()));
        assertNull(partnerFeedCache.get("social-unblock-sentinel"));
    }

    @Test
    void unfollowAndUnblock_WhenRelationshipDoesNotExist_ReturnNotFound() throws Exception {
        mockMvc.perform(put("/api/friends/unfollow/{userId}", userB.getUserId()))
                .andExpect(status().isNotFound());

        mockMvc.perform(put("/api/friends/unblock/{userId}", userB.getUserId()))
                .andExpect(status().isNotFound());
    }

    @Test
    void unfollowThenFollow_restoresSingleRelationship() throws Exception {
        mockMvc.perform(post("/api/friends/follow/{userId}", userB.getUserId()))
                .andExpect(status().isCreated());
        mockMvc.perform(put("/api/friends/unfollow/{userId}", userB.getUserId()))
                .andExpect(status().isNoContent());
        mockMvc.perform(post("/api/friends/follow/{userId}", userB.getUserId()))
                .andExpect(status().isCreated());

        assertTrue(followRepository.existsByFollowerIdAndFollowedId(userA.getUserId(), userB.getUserId()));
        assertEquals(1L, jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM follows WHERE follower_id = ? AND followed_id = ?",
                Long.class,
                userA.getUserId(),
                userB.getUserId()));
        assertEquals(1L, jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM follows WHERE follower_id = ? AND followed_id = ? AND deleted_at IS NULL",
                Long.class,
                userA.getUserId(),
                userB.getUserId()));
    }

    @Test
    void unblockThenBlock_restoresSingleRelationship() throws Exception {
        mockMvc.perform(post("/api/friends/block/{userId}", userB.getUserId()))
                .andExpect(status().isCreated());
        mockMvc.perform(put("/api/friends/unblock/{userId}", userB.getUserId()))
                .andExpect(status().isNoContent());
        mockMvc.perform(post("/api/friends/block/{userId}", userB.getUserId()))
                .andExpect(status().isCreated());

        assertTrue(blockRepository.existsByBlockerIdAndBlockedId(userA.getUserId(), userB.getUserId()));
        assertEquals(1L, jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM blocks WHERE blocker_id = ? AND blocked_id = ?",
                Long.class,
                userA.getUserId(),
                userB.getUserId()));
        assertEquals(1L, jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM blocks WHERE blocker_id = ? AND blocked_id = ? AND deleted_at IS NULL",
                Long.class,
                userA.getUserId(),
                userB.getUserId()));
    }

    @Test
    void blockUser_endsOnlyMatchesBetweenUsersAndClearsPartnerFeedCache() throws Exception {
        Pet petA = createPet(userA, "PetA", Gender.MALE);
        Pet petB = createPet(userB, "PetB", Gender.FEMALE);
        Pet otherPetA = createPet(userA, "OtherPetA", Gender.MALE);
        Pet petC = createPet(userC, "PetC", Gender.FEMALE);
        PetMatch relatedMatch = createMatch(petA, petB);
        PetMatch unrelatedMatch = createMatch(otherPetA, petC);

        Cache partnerFeedCache = cacheManager.getCache(PARTNER_FEED_CACHE_NAME);
        assertNotNull(partnerFeedCache);
        partnerFeedCache.put("social-block-sentinel", "cached");
        assertNotNull(partnerFeedCache.get("social-block-sentinel"));

        mockMvc.perform(post("/api/friends/block/{userId}", userB.getUserId()))
                .andExpect(status().isCreated());

        assertNotNull(matchRepository.findById(relatedMatch.getId()).orElseThrow().getEndedAt());
        assertNull(matchRepository.findById(unrelatedMatch.getId()).orElseThrow().getEndedAt());
        assertNull(partnerFeedCache.get("social-block-sentinel"));
    }

    @Test
    void followSelf_ShouldFail() throws Exception {
        mockMvc.perform(post("/api/friends/follow/{userId}", userA.getUserId()))
                .andExpect(status().isBadRequest());
    }

    @Test
    void getFollowing_ReturnsPaginatedResults() throws Exception {
        createFollows(userA, userB, userC, userD);

        mockMvc.perform(get("/api/friends/get-following/{userId}", userA.getUserId()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[0].follower.userId").value(userA.getUserId().toString()))
                .andExpect(jsonPath("$.content[0].followed.userId").value(userB.getUserId().toString()))
                .andExpect(jsonPath("$.content[1].follower.userId").value(userA.getUserId().toString()))
                .andExpect(jsonPath("$.content[1].followed.userId").value(userC.getUserId().toString()))
                .andExpect(jsonPath("$.content[2].follower.userId").value(userA.getUserId().toString()))
                .andExpect(jsonPath("$.content[2].followed.userId").value(userD.getUserId().toString()))
                .andExpect(jsonPath("$.totalPages").value(1))
                .andExpect(jsonPath("$.totalElements").value(3));
    }

    @Test
    void getFollowed_ReturnsPaginatedResults() throws Exception {
        createFollows(userB, userA);
        createFollows(userC, userA);
        createFollows(userD, userA);

        mockMvc.perform(get("/api/friends/get-followers/{userId}", userA.getUserId()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[0].follower.userId").value(userB.getUserId().toString()))
                .andExpect(jsonPath("$.content[0].followed.userId").value(userA.getUserId().toString()))
                .andExpect(jsonPath("$.content[1].follower.userId").value(userC.getUserId().toString()))
                .andExpect(jsonPath("$.content[1].followed.userId").value(userA.getUserId().toString()))
                .andExpect(jsonPath("$.content[2].follower.userId").value(userD.getUserId().toString()))
                .andExpect(jsonPath("$.content[2].followed.userId").value(userA.getUserId().toString()))
                .andExpect(jsonPath("$.totalPages").value(1))
                .andExpect(jsonPath("$.totalElements").value(3));
    }

    @Test
    void getFollowing_WithCustomPagination() throws Exception {
        createFollows(userA, userB, userC, userD);

        mockMvc.perform(get("/api/friends/get-following/{userId}?page=1&size=2", userA.getUserId()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content", hasSize(1)))
                .andExpect(jsonPath("$.totalPages").value(2))
                .andExpect(jsonPath("$.totalElements").value(3));
    }

    @Test
    void getFollowers_WithCustomPagination() throws Exception {
        createFollows(userB, userA);
        createFollows(userC, userA);
        createFollows(userD, userA);

        mockMvc.perform(get("/api/friends/get-followers/{userId}?page=1&size=2", userA.getUserId()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content", hasSize(1)))
                .andExpect(jsonPath("$.totalPages").value(2))
                .andExpect(jsonPath("$.totalElements").value(3));
    }

    @Test
    void getBlockedUsers_WithCustomPagination() throws Exception {
        createBlocks(userA, userB, userC, userD);

        mockMvc.perform(get("/api/friends/get-blocked-users?page=1&size=2"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content", hasSize(1)))
                .andExpect(jsonPath("$.totalPages").value(2))
                .andExpect(jsonPath("$.totalElements").value(3));
    }

    @Test
    void emptySocialPages_ReturnOkWithEmptyContent() throws Exception {
        mockMvc.perform(get("/api/friends/get-following/{userId}", userA.getUserId()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content", hasSize(0)))
                .andExpect(jsonPath("$.totalElements").value(0));

        mockMvc.perform(get("/api/friends/get-followers/{userId}", userA.getUserId()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content", hasSize(0)))
                .andExpect(jsonPath("$.totalElements").value(0));

        mockMvc.perform(get("/api/friends/get-blocked-users"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content", hasSize(0)))
                .andExpect(jsonPath("$.totalElements").value(0));
    }

    @Test
    void removedSocialEndpoints_ReturnNotFound() throws Exception {
        mockMvc.perform(get("/api/friends/is-blocking-exists/{id}", userB.getUserId()))
                .andExpect(status().isNotFound());

        mockMvc.perform(get("/api/friends/suggested"))
                .andExpect(status().isNotFound());
    }

    @Test
    void getFollowing_WithSorting() throws Exception {
        createFollows(userA, userB, userC);

        mockMvc.perform(get("/api/friends/get-following/{userId}?sortBy=createdAt&direction=desc", userA.getUserId()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[0].follower.userId").value(userA.getUserId().toString()))
                .andExpect(jsonPath("$.content[0].followed.userId").value(userC.getUserId().toString()))
                .andExpect(jsonPath("$.content[1].follower.userId").value(userA.getUserId().toString()))
                .andExpect(jsonPath("$.content[1].followed.userId").value(userB.getUserId().toString()));

        mockMvc.perform(get("/api/friends/get-following/{userId}?sortBy=createdAt&direction=asc", userA.getUserId()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[0].follower.userId").value(userA.getUserId().toString()))
                .andExpect(jsonPath("$.content[0].followed.userId").value(userB.getUserId().toString()))
                .andExpect(jsonPath("$.content[1].follower.userId").value(userA.getUserId().toString()))
                .andExpect(jsonPath("$.content[1].followed.userId").value(userC.getUserId().toString()));
    }

    @Test
    void getFollowers_WithSorting() throws Exception {
        createFollows(userB, userA);
        createFollows(userC, userA);

        mockMvc.perform(get("/api/friends/get-followers/{userId}?sortBy=createdAt&direction=desc", userA.getUserId()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[0].follower.userId").value(userC.getUserId().toString()))
                .andExpect(jsonPath("$.content[0].followed.userId").value(userA.getUserId().toString()))
                .andExpect(jsonPath("$.content[1].follower.userId").value(userB.getUserId().toString()))
                .andExpect(jsonPath("$.content[1].followed.userId").value(userA.getUserId().toString()));

        mockMvc.perform(get("/api/friends/get-followers/{userId}?sortBy=createdAt&direction=asc", userA.getUserId()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[0].follower.userId").value(userB.getUserId().toString()))
                .andExpect(jsonPath("$.content[0].followed.userId").value(userA.getUserId().toString()))
                .andExpect(jsonPath("$.content[1].follower.userId").value(userC.getUserId().toString()))
                .andExpect(jsonPath("$.content[1].followed.userId").value(userA.getUserId().toString()));
    }

    @Test
    void getBlockedUsers_WithSorting() throws Exception {
        createBlocks(userA, userB, userC, userD);

        mockMvc.perform(get("/api/friends/get-blocked-users?sortBy=createdAt&direction=desc"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[0].blocker.userId").value(userA.getUserId().toString()))
                .andExpect(jsonPath("$.content[0].blocked.userId").value(userD.getUserId().toString()))
                .andExpect(jsonPath("$.content[1].blocker.userId").value(userA.getUserId().toString()))
                .andExpect(jsonPath("$.content[1].blocked.userId").value(userC.getUserId().toString()))
                .andExpect(jsonPath("$.content[2].blocker.userId").value(userA.getUserId().toString()))
                .andExpect(jsonPath("$.content[2].blocked.userId").value(userB.getUserId().toString()));

        mockMvc.perform(get("/api/friends/get-blocked-users?sortBy=createdAt&direction=asc"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[0].blocker.userId").value(userA.getUserId().toString()))
                .andExpect(jsonPath("$.content[0].blocked.userId").value(userB.getUserId().toString()))
                .andExpect(jsonPath("$.content[1].blocker.userId").value(userA.getUserId().toString()))
                .andExpect(jsonPath("$.content[1].blocked.userId").value(userC.getUserId().toString()))
                .andExpect(jsonPath("$.content[2].blocker.userId").value(userA.getUserId().toString()))
                .andExpect(jsonPath("$.content[2].blocked.userId").value(userD.getUserId().toString()));
    }

    @Test
    void getFollowing_InvalidSortField() throws Exception {
        createFollows(userA, userB);

        mockMvc.perform(get("/api/friends/get-following/{userId}?sortBy=invalidField", userA.getUserId()))
                .andExpect(status().isBadRequest());
    }

    @Test
    void getBlocked_InvalidSortField() throws Exception {
        createBlocks(userA, userB, userC, userD);

        mockMvc.perform(get("/api/friends/get-blocked-users?sortBy=invalidField"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void getNumberOfFollowing_Success() throws Exception {
        createFollows(userA, userB, userC);

        mockMvc.perform(get("/api/friends/get-number-of-following/{userId}", userA.getUserId()))
                .andExpect(status().isOk())
                .andExpect(content().string("2"));
    }

    @Test
    void getNumberOfFollowing_Zero() throws Exception {
        mockMvc.perform(get("/api/friends/get-number-of-following/{userId}", userA.getUserId()))
                .andExpect(status().isOk())
                .andExpect(content().string("0"));
    }

    @Test
    void getNumberOfFollowers_Success() throws Exception {
        createFollows(userB, userA);
        createFollows(userC, userA);
        createFollows(userD, userA);

        mockMvc.perform(get("/api/friends/get-number-of-followers/{userId}", userA.getUserId()))
                .andExpect(status().isOk())
                .andExpect(content().string("3"));
    }

    @Test
    void getNumberOfBlockedUsers_Success() throws Exception {
        friendService.blockUser(userA.getUserId(), userB.getUserId());
        friendService.blockUser(userA.getUserId(), userC.getUserId());

        mockMvc.perform(get("/api/friends/get-number-of-blocked-users"))
                .andExpect(status().isOk())
                .andExpect(content().string("2"));
    }

    @Test
    void getNumberOfBlockedUsers_Zero() throws Exception {
        mockMvc.perform(get("/api/friends/get-number-of-blocked-users"))
                .andExpect(status().isOk())
                .andExpect(content().string("0"));
    }
}
