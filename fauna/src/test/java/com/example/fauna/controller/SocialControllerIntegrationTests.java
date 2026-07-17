package com.example.fauna.controller;

import com.example.fauna.TestDataUtil;
import com.example.fauna.model.entity.principal.UserPrincipal;
import com.example.fauna.model.entity.friends_and_chats.Block;
import com.example.fauna.model.entity.user_management.User;
import com.example.fauna.repository.friends_and_chats.BlockRepository;
import com.example.fauna.repository.friends_and_chats.FollowRepository;
import com.example.fauna.repository.user_management.UserRepository;
import com.example.fauna.service.friends_and_chats.IFriendService;
import com.example.fauna.support.IntegrationTestBase;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.transaction.annotation.Transactional;

import java.util.UUID;

import static org.hamcrest.collection.IsCollectionWithSize.hasSize;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.util.AssertionErrors.assertFalse;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@Transactional
public class FriendControllerIntegrationTests extends IntegrationTestBase {

    @Autowired
    private UserRepository userRepository;
    @Autowired
    private BlockRepository blockRepository;
    @Autowired
    private FollowRepository followRepository;
    @Autowired
    private IFriendService friendService;

    private User userA;
    private User userB;
    private User userC;
    private User userD;

    @BeforeEach
    void setup() {
        blockRepository.deleteAll();
        followRepository.deleteAll();
        userRepository.deleteAll();

        userA = userRepository.save(TestDataUtil.createTestUser("userA"));
        userB = userRepository.save(TestDataUtil.createTestUser("UserB"));
        userC = userRepository.save(TestDataUtil.createTestUser("UserC"));
        userD = userRepository.save(TestDataUtil.createTestUser("UserD"));

        UserPrincipal userPrincipal = new UserPrincipal(userA);
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(
                        userPrincipal,
                        null,
                        userPrincipal.getAuthorities()
                )
        );
    }

    @AfterEach
    void tearDown() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void checkIsBlockingExists_ShouldSuccess() throws Exception {
        blockRepository.save(Block.builder()
                .blockerId(userA.getUserId())
                .blockedId(userB.getUserId())
                .build());

        mockMvc.perform(get("/api/friends/is-blocking-exists/{id}", userB.getUserId()))
                .andExpect(status().isOk())
                .andExpect(content().string("true"));

        blockRepository.save(Block.builder()
                .blockerId(userB.getUserId())
                .blockedId(userA.getUserId())
                .build());

        mockMvc.perform(get("/api/friends/is-blocking-exists/{id}", userB.getUserId()))
                .andExpect(status().isOk())
                .andExpect(content().string("true"));
    }

    @Test
    void checkIsBlockingExists_ShouldFail() throws Exception {
        mockMvc.perform(get("/api/friends/is-blocking-exists/{id}", userB.getUserId()))
                .andExpect(status().isOk())
                .andExpect(content().string("false"));

        mockMvc.perform(post("/api/friends/block/{userId}", userB.getUserId()))
                .andExpect(status().isCreated());

        mockMvc.perform(put("/api/friends/unblock/{userId}", userB.getUserId()))
                .andExpect(status().isNoContent());

        mockMvc.perform(get("/api/friends/is-blocking-exists/{id}", userB.getUserId()))
                .andExpect(status().isOk())
                .andExpect(content().string("false"));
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
    void blockUser_WhenFollowing_ShouldCleanupFollows() throws Exception {
        friendService.followUser(userA.getUserId(), userB.getUserId());
        friendService.followUser(userB.getUserId(), userA.getUserId());

        mockMvc.perform(post("/api/friends/block/{userId}", userB.getUserId())
                        .with(user(new UserPrincipal(userA))))
                .andExpect(status().isCreated());
        assertFalse("", followRepository.existsByFollowerIdAndFollowedId(userA.getUserId(), userB.getUserId()));
        assertFalse("", followRepository.existsByFollowerIdAndFollowedId(userB.getUserId(), userA.getUserId()));
        assertTrue(blockRepository.existsByBlockerIdAndBlockedId(userA.getUserId(), userB.getUserId()));
    }

    @Test
    void followUser_Success() throws Exception {
        mockMvc.perform(post("/api/friends/follow/{userId}", userB.getUserId()))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.follower.userId").value(userA.getUserId().toString()))
                .andExpect(jsonPath("$.followed.userId").value(userB.getUserId().toString()));

        assertTrue(followRepository.existsByFollowerIdAndFollowedId(userA.getUserId(), userB.getUserId()));
    }

    @Test
    void followUser_WhenBlocked_ShouldFail() throws Exception {
        blockRepository.save(Block.builder()
                .blockerId(userB.getUserId())
                .blockedId(userA.getUserId())
                .build());

        mockMvc.perform(post("/api/friends/follow/{userId}", userB.getUserId()))
                .andExpect(status().isForbidden());
    }

    @Test
    void unfollowUser_Success() throws Exception {
        friendService.followUser(userA.getUserId(), userB.getUserId());

        mockMvc.perform(put("/api/friends/unfollow/{userId}", userB.getUserId()))
                .andExpect(status().isNoContent());

        assertFalse("", followRepository.existsByFollowerIdAndFollowedId(userA.getUserId(), userB.getUserId()));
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

    private void setupSecurityContext(User user) {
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
}
