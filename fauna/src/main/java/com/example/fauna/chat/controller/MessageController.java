package com.example.fauna.chat.controller;

import com.example.fauna._common.annotation.RateLimit;
import com.example.fauna.chat.model.dto.*;
import com.example.fauna.chat.model.enums.MessageReact;
import com.example.fauna.chat.model.enums.MessageStatus;
import com.example.fauna.chat.service.contract.IMessageService;
import com.example.fauna.user.model.misc.UserPrincipal;
import com.example.fauna._common.util.SecurityUtils;
import com.example.fauna._common.util.SyncETag;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.time.Instant;
import java.util.UUID;

@RestController
@RequestMapping("/api/messages")
@RequiredArgsConstructor
@Tag(name = "Message", description = "Endpoints for managing chat messages and reactions")
public class MessageController {

    private final IMessageService messageService;


    @Operation(summary = "Get total unread count of messages")
    @GetMapping("/unread-count")
    @RateLimit
    public ResponseEntity<Long> getTotalUnreadCount() {
        UUID userId = SecurityUtils.getCurrentUser().getUserId();
        long count = messageService.getTotalUnreadCount(userId);
        return ResponseEntity.ok(count);
    }

    @Operation(summary = "Send a new message in a chat")
    @PostMapping("/send")
    @RateLimit
    public ResponseEntity<MessageDTO> sendMessage(@RequestBody SendMessageDTO sendMessageDTO) {
        UserPrincipal userPrincipal = SecurityUtils.getCurrentUser();
        UUID userId = userPrincipal.getUserId();
        MessageDTO saved = messageService.sendMessage(sendMessageDTO, userId);
        return ResponseEntity.ok(saved);
    }

    @Operation(summary = "Poll for changes in an open thread since a cursor (new/edited/deleted/reacted)")
    @GetMapping("/sync")
    @RateLimit(requests = 120, duration = 60)
    public ResponseEntity<MessageSyncDTO> sync(
            @RequestParam UUID chatId,
            @RequestParam(required = false) Instant since,
            @RequestParam(defaultValue = "100") int limit,
            @RequestHeader(value = HttpHeaders.IF_NONE_MATCH, required = false) String ifNoneMatch) {
        UUID userId = SecurityUtils.getCurrentUser().getUserId();
        Instant now = Instant.now();
        int cappedLimit = Math.min(Math.max(limit, 1), 200);

        Instant maxUpdated = messageService.messageSyncFingerprint(chatId, userId);
        String etag = SyncETag.of(chatId, false, maxUpdated);
        if (etag.equals(ifNoneMatch)) {
            return ResponseEntity.status(HttpStatus.NOT_MODIFIED).eTag(etag).build();
        }

        MessageSyncDTO body = messageService.getMessageSync(chatId, userId, since, cappedLimit, now);
        return ResponseEntity.ok().eTag(etag).body(body);
    }

    @Operation(summary = "Get paginated messages for a specific chat")
    @GetMapping("/chat/{chatId}")
    @RateLimit
    public ResponseEntity<Page<MessageDTO>> getMessagesByChat(
            @PathVariable UUID chatId,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {

        UserPrincipal userPrincipal = SecurityUtils.getCurrentUser();
        UUID userId = userPrincipal.getUserId();
        Page<MessageDTO> historyPage = messageService.getMessagesByChat(chatId, userId, page, size);
        return ResponseEntity.ok(historyPage);
    }

    @Operation(summary = "Get a message by its ID")
    @GetMapping("/{messageId}")
    @RateLimit
    public ResponseEntity<MessageDTO> getMessageById(@PathVariable UUID messageId) {
        UserPrincipal userPrincipal = SecurityUtils.getCurrentUser();
        UUID userId = userPrincipal.getUserId();
        return ResponseEntity.ok(messageService.getMessageById(messageId, userId));
    }

    @Operation(summary = "Edit the content of a message")
    @PatchMapping("/{messageId}/content")
    @RateLimit
    public ResponseEntity<MessageDTO> updateMessageContent(@PathVariable UUID messageId,
                                                           @RequestBody UpdateMessageContentDTO updateMessageContentDTO) {
        UserPrincipal userPrincipal = SecurityUtils.getCurrentUser();
        UUID userId = userPrincipal.getUserId();

        String content = updateMessageContentDTO.getContent();

        MessageDTO updatedMessage = messageService.updateMessageContent(messageId, userId, content);
        return ResponseEntity.ok(updatedMessage);
    }

    @Operation(summary = "Update the status of a message (e.g., read)")
    @PatchMapping("/{messageId}/status")
    @RateLimit
    public ResponseEntity<MessageDTO> updateMessageStatus(@PathVariable UUID messageId,
                                                          @RequestBody UpdateMessageStatusDTO updateMessageStatusDTO) {
        UserPrincipal userPrincipal = SecurityUtils.getCurrentUser();
        UUID userId = userPrincipal.getUserId();

        MessageStatus messageStatus = updateMessageStatusDTO.getMessageStatus();
        MessageDTO updatedMessage = messageService.updateMessageStatus(messageId, userId, messageStatus);
        return ResponseEntity.ok(updatedMessage);
    }

    @Operation(summary = "React to a message")
    @PutMapping("/{messageId}/reaction")
    @RateLimit
    public ResponseEntity<MessageReactionDTO> reactToMessage(@PathVariable UUID messageId,
                                                             @RequestBody UpdateMessageReactDTO updateMessageReact) {
        UserPrincipal userPrincipal = SecurityUtils.getCurrentUser();
        UUID userId = userPrincipal.getUserId();

        MessageReact messageReact = updateMessageReact.getMessageReact();
        MessageReactionDTO messageReactionDTO = messageService.reactToMessage(messageId, userId, messageReact);
        return ResponseEntity.ok(messageReactionDTO);
    }

    // remove react
    @Operation(summary = "Remove your reaction from a message")
    @DeleteMapping("/{messageId}/reaction")
    @RateLimit
    public ResponseEntity<Void> removeReactionFromMessage(@PathVariable UUID messageId) {
        UserPrincipal userPrincipal = SecurityUtils.getCurrentUser();
        UUID userId = userPrincipal.getUserId();
        messageService.removeReaction(messageId, userId);
        return ResponseEntity.noContent().build();
    }

    @Operation(summary = "Delete a message")
    @DeleteMapping("/{messageId}")
    @RateLimit
    public ResponseEntity<Void> deleteMessage(@PathVariable UUID messageId) {
        UserPrincipal userPrincipal = SecurityUtils.getCurrentUser();
        UUID userId = userPrincipal.getUserId();
        messageService.deleteMessage(messageId, userId);
        return ResponseEntity.noContent().build();
    }
}
