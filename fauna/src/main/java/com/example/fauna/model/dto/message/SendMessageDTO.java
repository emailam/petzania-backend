package com.example.fauna.model.dto.message;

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

    @Size(max = 1000)
    private String content;

    private UUID replyToMessageId;

    private UUID mediaId;

    private boolean isFile;
}
