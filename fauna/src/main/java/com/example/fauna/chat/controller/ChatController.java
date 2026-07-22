package com.example.fauna.chat.controller;


import com.example.fauna.chat.model.dto.ChatDTO;
import com.example.fauna.chat.model.dto.ChatSyncDTO;
import com.example.fauna.chat.service.contract.IChatService;
import com.example.fauna.chat.model.dto.UpdateUserChatDTO;
import com.example.fauna.chat.model.dto.UserChatDTO;
import com.example.fauna._common.annotation.RateLimit;
import com.example.fauna.user.model.misc.UserPrincipal;
import com.example.fauna._common.util.SecurityUtils;
import com.example.fauna._common.util.SyncETag;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/chats")
@RequiredArgsConstructor
@Tag(name = "Chat", description = "Endpoints for managing user chats and conversations")
public class ChatController {

    private final IChatService chatService;

    @Operation(summary = "Create a new chat or return existing one between two users")
    @PostMapping("/user/{user2Id}")
    @RateLimit
    public ResponseEntity<ChatDTO> createChatIfNotExists(@PathVariable(name = "user2Id") UUID user2Id) {
        UserPrincipal userPrincipal = SecurityUtils.getCurrentUser();
        UUID user1Id = userPrincipal.getUserId();
        ChatDTO chatDTO = chatService.createChatIfNotExists(user1Id, user2Id);
        return ResponseEntity.status(HttpStatus.CREATED).body(chatDTO);
    }

    @Operation(summary = "Get a specific chat by ID for the current user")
    @GetMapping("{chatId}")
    @RateLimit
    public ResponseEntity<ChatDTO> getChatById(@PathVariable(name = "chatId") UUID chatId) {
        UserPrincipal userPrincipal = SecurityUtils.getCurrentUser();
        UUID userId = userPrincipal.getUserId();
        return ResponseEntity.ok(chatService.getChatById(chatId, userId));
    }

    @Operation(summary = "Get all chats for the current user")
    @GetMapping
    @RateLimit
    public ResponseEntity<List<ChatDTO>> getUserChats() {
        UserPrincipal userPrincipal = SecurityUtils.getCurrentUser();
        UUID userId = userPrincipal.getUserId();
        return ResponseEntity.ok(chatService.getChatsForUser(userId));
    }

    @Operation(summary = "Poll for chat-list changes since a cursor (hasNew flag + deltas)")
    @GetMapping("/sync")
    @RateLimit(requests = 120, duration = 60)
    public ResponseEntity<ChatSyncDTO> sync(
            @RequestParam(required = false) Instant since,
            @RequestHeader(value = HttpHeaders.IF_NONE_MATCH, required = false) String ifNoneMatch) {
        UUID userId = SecurityUtils.getCurrentUser().getUserId();
        Instant now = Instant.now();

        boolean hasNew = chatService.hasUnreadChats(userId);
        Instant maxUpdated = chatService.latestChatTimestamp(userId);
        String etag = SyncETag.of(userId, hasNew, maxUpdated);
        if (etag.equals(ifNoneMatch)) {
            return ResponseEntity.status(HttpStatus.NOT_MODIFIED).eTag(etag).build();
        }

        ChatSyncDTO body = chatService.getChatSync(userId, since, hasNew, now);
        return ResponseEntity.ok().eTag(etag).body(body);
    }

    @Operation(summary = "Get a specific userChat by chat ID for the current user")
    @GetMapping("{chatId}/user-chat")
    @RateLimit
    public ResponseEntity<UserChatDTO> getUserChatByChatId(@PathVariable(name = "chatId") UUID chatId) {
        UserPrincipal userPrincipal = SecurityUtils.getCurrentUser();
        UUID userId = userPrincipal.getUserId();
        return ResponseEntity.ok(chatService.getUserChatById(chatId, userId));
    }

    @Operation(summary = "Partially update a user chat (like renaming, muting, etc.)")
    @PatchMapping("/{chatId}")
    @RateLimit
    public ResponseEntity<UserChatDTO> partialUpdateUserChat(@PathVariable(name = "chatId") UUID chatId,
                                                      @RequestBody UpdateUserChatDTO updateUserChatDTO) {
        UserPrincipal userPrincipal = SecurityUtils.getCurrentUser();
        UUID userId = userPrincipal.getUserId();
        return ResponseEntity.ok(chatService.partialUpdateUserChat(chatId, userId, updateUserChatDTO));
    }

    @Operation(summary = "Delete a user chat entry (without affecting the other user)")
    @DeleteMapping("/user/{userChatId}")
    @RateLimit
    public ResponseEntity<Void> deleteUserChatById(@PathVariable(name = "userChatId") UUID userChatId) {
        UserPrincipal userPrincipal = SecurityUtils.getCurrentUser();
        UUID userId = userPrincipal.getUserId();
        chatService.deleteUserChatById(userChatId, userId);
        return new ResponseEntity<>(HttpStatus.NO_CONTENT);
    }
}

