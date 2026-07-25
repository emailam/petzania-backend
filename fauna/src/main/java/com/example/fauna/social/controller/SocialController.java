package com.example.fauna.social.controller;

import com.example.fauna._common.annotation.RateLimit;
import com.example.fauna.social.model.dto.BlockDTO;
import com.example.fauna.social.model.dto.FollowDTO;
import com.example.fauna.social.service.contract.ISocialService;
import com.example.fauna.user.model.dto.user.UserProfileDTO;
import com.example.fauna.user.model.misc.UserPrincipal;
import com.example.fauna.user.service.contract.IUserService;
import com.example.fauna._common.util.SecurityUtils;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.AllArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.UUID;

@AllArgsConstructor
@RestController
@RequestMapping("/api/friends")
@Tag(name = "Friend", description = "Operations related to follows and blocks")
public class SocialController {
    private final ISocialService friendService;
    private final IUserService userService;

    @Operation(summary = "Follow user", description = "Follow another user by their ID")
    @PostMapping("/follow/{userId}")
    @RateLimit
    public ResponseEntity<FollowDTO> followUser(@PathVariable UUID userId) {
        UserPrincipal userPrincipal = SecurityUtils.getCurrentUser();
        return ResponseEntity.status(HttpStatus.CREATED).body(friendService.followUser(userPrincipal.getUserId(), userId));
    }

    @Operation(summary = "Unfollow user", description = "Unfollow a user by their ID")
    @PutMapping("/unfollow/{userId}")
    @RateLimit
    public ResponseEntity<String> unfollowUser(@PathVariable UUID userId) {
        UserPrincipal userPrincipal = SecurityUtils.getCurrentUser();
        friendService.unfollowUser(userPrincipal.getUserId(), userId);
        return ResponseEntity.status(HttpStatus.NO_CONTENT).body("Follow was removed successfully!");
    }

    @Operation(summary = "Block user", description = "Block a user by their ID")
    @PostMapping("/block/{userId}")
    @RateLimit
    public ResponseEntity<BlockDTO> blockUser(@PathVariable UUID userId) {
        UserPrincipal userPrincipal = SecurityUtils.getCurrentUser();
        return ResponseEntity.status(HttpStatus.CREATED).body(friendService.blockUser(userPrincipal.getUserId(), userId));
    }

    @Operation(summary = "Unblock user", description = "Unblock a previously blocked user by their ID")
    @PutMapping("/unblock/{userId}")
    @RateLimit
    public ResponseEntity<String> unblockUser(@PathVariable UUID userId) {
        UserPrincipal userPrincipal = SecurityUtils.getCurrentUser();
        friendService.unblockUser(userPrincipal.getUserId(), userId);
        return ResponseEntity.status(HttpStatus.NO_CONTENT).body("Block was removed successfully!");
    }

    @Operation(summary = "Get following users", description = "Retrieve a paginated list of users a user is following")
    @GetMapping("/get-following/{userId}")
    @RateLimit
    public ResponseEntity<Page<FollowDTO>> getFollowing(
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "10") int size,
            @RequestParam(defaultValue = "createdAt") String sortBy,
            @RequestParam(defaultValue = "asc") String direction,
            @PathVariable("userId") UUID userId) {
        UserPrincipal userPrincipal = SecurityUtils.getCurrentUser();
        Page<FollowDTO> followDTOS = friendService.getFollowing(userId, page, size, sortBy, direction);
        return followDTOS.isEmpty() ? ResponseEntity.noContent().build() : ResponseEntity.ok(followDTOS);
    }

    @Operation(summary = "Get followers", description = "Retrieve a paginated list of users following a user")
    @GetMapping("/get-followers/{userId}")
    @RateLimit
    public ResponseEntity<Page<FollowDTO>> getFollowers(
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "10") int size,
            @RequestParam(defaultValue = "createdAt") String sortBy,
            @RequestParam(defaultValue = "asc") String direction,
            @PathVariable("userId") UUID userId) {
        UserPrincipal userPrincipal = SecurityUtils.getCurrentUser();
        Page<FollowDTO> followDTOS = friendService.getFollowers(userId, page, size, sortBy, direction);
        return followDTOS.isEmpty() ? ResponseEntity.noContent().build() : ResponseEntity.ok(followDTOS);
    }

    @Operation(summary = "Get blocked users", description = "Retrieve a list of users blocked by the current user")
    @GetMapping("/get-blocked-users")
    @RateLimit
    public ResponseEntity<Page<BlockDTO>> getBlockedUsers(
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "10") int size,
            @RequestParam(defaultValue = "createdAt") String sortBy,
            @RequestParam(defaultValue = "asc") String direction) {
        UserPrincipal userPrincipal = SecurityUtils.getCurrentUser();
        Page<BlockDTO> blockDTOS = friendService.getBlockedUsers(userPrincipal.getUserId(), page, size, sortBy, direction);
        return blockDTOS.isEmpty() ? ResponseEntity.noContent().build() : ResponseEntity.ok(blockDTOS);
    }

    @Operation(summary = "Get number of following users", description = "Returns the total number of users a specific user is following")
    @GetMapping("/get-number-of-following/{userId}")
    @RateLimit
    public ResponseEntity<Integer> getNumberOfFollowing(@PathVariable("userId") UUID userId) {
        UserPrincipal userPrincipal = SecurityUtils.getCurrentUser();
        int count = friendService.getFollowingCount(userId);
        return ResponseEntity.ok(count);
    }

    @Operation(summary = "Get number of followers", description = "Returns the total number of users following a specific user")
    @GetMapping("/get-number-of-followers/{userId}")
    @RateLimit
    public ResponseEntity<Integer> getNumberOfFollowers(@PathVariable("userId") UUID userId) {
        UserPrincipal userPrincipal = SecurityUtils.getCurrentUser();
        int count = friendService.getFollowersCount(userId);
        return ResponseEntity.ok(count);
    }

    @Operation(summary = "Get number of blocked users", description = "Returns the total number of users blocked by the current user")
    @GetMapping("/get-number-of-blocked-users")
    @RateLimit
    public ResponseEntity<Integer> getNumberOfBlockedUsers() {
        UserPrincipal userPrincipal = SecurityUtils.getCurrentUser();
        int count = friendService.getBlockedUsersCount(userPrincipal.getUserId());
        return ResponseEntity.ok(count);
    }

    @Operation(summary = "Check Whether There is Exists Blocking Between The Two Users")
    @GetMapping("/is-blocking-exists/{id}")
    @RateLimit
    public ResponseEntity<Boolean> isBlockingExists(@PathVariable("id") UUID userId2) {
        UserPrincipal userPrincipal = SecurityUtils.getCurrentUser();
        UUID userId1 = userPrincipal.getUserId();
        boolean result = friendService.isBlockingExists(userId1, userId2);
        return ResponseEntity.ok().body(result);
    }

    @Operation(summary = "Check Whether The First User is Following This User")
    @GetMapping("/is-following/{id}")
    @RateLimit
    public ResponseEntity<Boolean> isFollowingExists(@PathVariable("id") UUID followed) {
        UserPrincipal userPrincipal = SecurityUtils.getCurrentUser();
        UUID follower = userPrincipal.getUserId();
        boolean result = friendService.isFollowingExists(follower, followed);
        return ResponseEntity.ok().body(result);
    }

    @Operation(summary = "Suggested users sorted by follower count (cold-start / empty search)")
    @GetMapping("/suggested")
    @RateLimit
    public ResponseEntity<Page<UserProfileDTO>> getSuggestedUsers(
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "10") int size) {
        UserPrincipal userPrincipal = SecurityUtils.getCurrentUser();
        Page<UserProfileDTO> users = userService.getSuggestedUsers(userPrincipal.getUserId(), page, size);
        return users.isEmpty() ? ResponseEntity.noContent().build() : ResponseEntity.ok(users);
    }
}
