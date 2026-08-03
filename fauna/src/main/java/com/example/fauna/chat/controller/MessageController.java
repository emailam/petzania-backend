package com.example.fauna.chat.controller;

import com.example.fauna._common.annotation.RateLimit;
import com.example.fauna._common.model.dto.UnreadStatusDTO;
import com.example.fauna.chat.model.dto.*;
import com.example.fauna.chat.model.enums.MessageReact;
import com.example.fauna.chat.service.contract.IMessageService;
import com.example.fauna.user.model.misc.UserPrincipal;
import com.example.fauna._common.util.SecurityUtils;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.UUID;

@RestController
@RequestMapping("/api/messages")
@RequiredArgsConstructor
@Tag(name = "Message", description = "Endpoints for managing chat messages and reactions")
public class MessageController {

    private final IMessageService messageService;


    @Operation(summary = "Send a new message in a chat")
    @PostMapping("/send")
    @RateLimit
    public ResponseEntity<MessageDTO> sendMessage(@Valid @RequestBody SendMessageDTO sendMessageDTO) {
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

    @Operation(summary = "Check whether the current user has unread chat messages")
    @GetMapping("/has-unread")
    @RateLimit
    public ResponseEntity<UnreadStatusDTO> hasUnreadMessages() {
        UserPrincipal userPrincipal = SecurityUtils.getCurrentUser();
        boolean hasUnread = messageService.hasUnreadMessages(userPrincipal.getUserId());
        return ResponseEntity.ok(new UnreadStatusDTO(hasUnread));
    }

    @Operation(summary = "Edit the content of a message")
    @PatchMapping("/{messageId}/content")
    @RateLimit
    public ResponseEntity<MessageDTO> updateMessageContent(@PathVariable UUID messageId,
                                                           @Valid @RequestBody UpdateMessageContentDTO updateMessageContentDTO) {
        UserPrincipal userPrincipal = SecurityUtils.getCurrentUser();
        UUID userId = userPrincipal.getUserId();

        String content = updateMessageContentDTO.getContent();

        MessageDTO updatedMessage = messageService.updateMessageContent(messageId, userId, content);
        return ResponseEntity.ok(updatedMessage);
    }

    @Operation(summary = "Mark incoming messages as read through a message")
    @PatchMapping("/chat/{chatId}/read/{upToMessageId}")
    @RateLimit
    public ResponseEntity<Void> markMessagesRead(@PathVariable UUID chatId,
                                                 @PathVariable UUID upToMessageId) {
        UserPrincipal userPrincipal = SecurityUtils.getCurrentUser();
        UUID userId = userPrincipal.getUserId();
        messageService.markMessagesRead(chatId, upToMessageId, userId);
        return ResponseEntity.noContent().build();
    }

    @Operation(summary = "React to a message")
    @PutMapping("/{messageId}/reaction")
    @RateLimit
    public ResponseEntity<MessageDTO> reactToMessage(@PathVariable UUID messageId,
                                                     @Valid @RequestBody UpdateMessageReactDTO updateMessageReact) {
        UserPrincipal userPrincipal = SecurityUtils.getCurrentUser();
        UUID userId = userPrincipal.getUserId();

        MessageReact messageReact = updateMessageReact.getMessageReact();
        return ResponseEntity.ok(messageService.reactToMessage(messageId, userId, messageReact));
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
