package com.example.registrationmodule.controller.friends_and_chats;

import com.example.registrationmodule.annotation.RateLimit;
import com.example.registrationmodule.model.dto.message.*;
import com.example.registrationmodule.model.enumeration.MessageReact;
import com.example.registrationmodule.model.enumeration.MessageStatus;
import com.example.registrationmodule.model.entity.principal.UserPrincipal;
import com.example.registrationmodule.service.friends_and_chats.IMessageService;
import com.example.registrationmodule.util.SecurityUtils;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;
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

    @Operation(summary = "Get all reactions for a message")
    @GetMapping("/{messageId}/reactions")
    @RateLimit
    public ResponseEntity<List<MessageReactionDTO>> getReactionsForMessage(@PathVariable UUID messageId) {
        UserPrincipal userPrincipal = SecurityUtils.getCurrentUser();
        UUID userId = userPrincipal.getUserId();
        return ResponseEntity.ok(messageService.getReactionsForMessage(messageId, userId));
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
