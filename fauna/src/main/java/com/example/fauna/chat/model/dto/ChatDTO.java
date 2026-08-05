package com.example.fauna.chat.model.dto;

import com.example.fauna.chat.model.enums.MessageStatus;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.Instant;
import java.util.UUID;

@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class ChatDTO {
    private UUID chatId;

    private UUID otherUserId;
    private String otherUserName;
    private String otherUserImageUrl;
    private boolean otherUserOnline;

    private String lastMessageContent;
    private Instant lastMessageTimestamp;
    private MessageStatus lastMessageStatus;
    private boolean lastMessageFromCurrentUser;
    private boolean lastMessageFile;
}
