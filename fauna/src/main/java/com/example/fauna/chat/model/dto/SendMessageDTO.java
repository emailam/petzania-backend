package com.example.fauna.chat.model.dto;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.UUID;

@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class SendMessageDTO {

    @NotNull
    private UUID chatId;

    /** Optional client-generated UUID; same value on retry returns the existing message. */
    private UUID clientMessageId;

    @Size(max = 1000)
    private String content;

    private UUID replyToMessageId;

    private UUID mediaId;

    private boolean isFile;
}
