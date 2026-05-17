package com.example.registrationmodule.controller.friends_and_chats;

import com.example.registrationmodule.annotation.RateLimit;
import com.example.registrationmodule.model.dto.friend.BlockDTO;
import com.example.registrationmodule.model.dto.friend.FollowDTO;
import com.example.registrationmodule.model.dto.friend.FriendDTO;
import com.example.registrationmodule.model.dto.friend.FriendRequestDTO;
import com.example.registrationmodule.model.entity.principal.UserPrincipal;
import com.example.registrationmodule.service.friends_and_chats.IFriendService;
import com.example.registrationmodule.util.SecurityUtils;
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
@Tag(name = "Friend", description = "Operations related to friend requests, friendships, follows, and blocks")
public class FriendController {
    private final IFriendService friendService;

    @Operation(summary = "Send friend request", description = "Send a friend request to another user by their ID")
    @PostMapping("/send-request/{receiverId}")
    @RateLimit
    public ResponseEntity<FriendRequestDTO> sendFriendRequest(@PathVariable UUID receiverId) {
        UserPrincipal userPrincipal = SecurityUtils.getCurrentUser();
        return ResponseEntity.status(HttpStatus.CREATED).body(friendService.sendFriendRequest(userPrincipal.getUserId(), receiverId));
    }

    @Operation(summary = "Accept friend request", description = "Accept a pending friend request by request ID")
    @PostMapping("/accept-request/{requestId}")
    @RateLimit
    public ResponseEntity<FriendDTO> acceptFriendRequest(@PathVariable UUID requestId) {
        UserPrincipal userPrincipal = SecurityUtils.getCurrentUser();
        return ResponseEntity.status(HttpStatus.CREATED).body(friendService.acceptFriendRequest(requestId, userPrincipal.getUserId()));
    }

    @Operation(summary = "Decline friend request", description = "Decline a pending friend request by request ID")
    @PutMapping("/cancel-request/{requestId}")
    @RateLimit
    public ResponseEntity<String> declineFriendRequest(@PathVariable UUID requestId) {
        UserPrincipal userPrincipal = SecurityUtils.getCurrentUser();
        friendService.cancelFriendRequest(requestId, userPrincipal.getUserId());
        return ResponseEntity.status(HttpStatus.NO_CONTENT).body("Request was removed successfully!");
    }

    @Operation(summary = "Remove friend", description = "Remove an existing friend by friend ID")
    @DeleteMapping("/remove/{friendId}")
    @RateLimit
    public ResponseEntity<String> removeFriend(@PathVariable UUID friendId) {
        UserPrincipal userPrincipal = SecurityUtils.getCurrentUser();
        friendService.removeFriend(userPrincipal.getUserId(), friendId);
        return ResponseEntity.status(HttpStatus.NO_CONTENT).body("Friend was removed successfully!");
    }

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

    @Operation(summary = "Get friends list", description = "Retrieve all friends for a user")
    @GetMapping("/get-friends/{userId}")
    @RateLimit
    public ResponseEntity<Page<FriendDTO>> getFriends(
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "10") int size,
            @RequestParam(defaultValue = "createdAt") String sortBy,
            @RequestParam(defaultValue = "asc") String direction,
            @PathVariable("userId") UUID userId) {
        UserPrincipal userPrincipal = SecurityUtils.getCurrentUser();
        Page<FriendDTO> friendDTOS = friendService.getFriendships(userId, page, size, sortBy, direction);
        return friendDTOS.isEmpty() ? ResponseEntity.noContent().build() : ResponseEntity.ok(friendDTOS);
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

    @Operation(summary = "Get all received friend requests", description = "Returns a list of received friend requests for the current user")
    @GetMapping("/received-requests")
    @RateLimit
    public ResponseEntity<Page<FriendRequestDTO>> getReceivedFriendRequests(
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "10") int size,
            @RequestParam(defaultValue = "createdAt") String sortBy,
            @RequestParam(defaultValue = "desc") String direction) {
        UserPrincipal userPrincipal = SecurityUtils.getCurrentUser();
        Page<FriendRequestDTO> requests = friendService.getReceivedFriendRequests(userPrincipal.getUserId(), page, size, sortBy, direction);
        return requests.isEmpty() ? ResponseEntity.noContent().build() : ResponseEntity.ok(requests);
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

    @Operation(summary = "Get number of friends", description = "Returns the total number of friends a user has")
    @GetMapping("/get-number-of-friends/{userId}")
    @RateLimit
    public ResponseEntity<Integer> getNumberOfFriends(@PathVariable("userId") UUID userId) {
        UserPrincipal userPrincipal = SecurityUtils.getCurrentUser();
        return ResponseEntity.ok(friendService.getNumberOfFriends(userId));
    }

    @Operation(summary = "Check Whether The Two Users Are Friends")
    @GetMapping("/is-friend/{id}")
    @RateLimit
    public ResponseEntity<Boolean> isFriend(@PathVariable("id") UUID userId2) {
        UserPrincipal userPrincipal = SecurityUtils.getCurrentUser();
        UUID userId1 = userPrincipal.getUserId();
        boolean result = friendService.isFriendshipExistsByUsersId(userId1, userId2);
        return ResponseEntity.ok().body(result);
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


    @Operation(summary = "Check Whether There exists a Friend Request")
    @GetMapping("/is-friend-request-exists/{id}")
    @RateLimit
    public ResponseEntity<UUID> isFriendRequestExists(@PathVariable("id") UUID receiver) {
        UserPrincipal userPrincipal = SecurityUtils.getCurrentUser();
        UUID sender = userPrincipal.getUserId();
        UUID result = friendService.isFriendRequestExists(sender, receiver);
        return ResponseEntity.ok().body(result);
    }


}
