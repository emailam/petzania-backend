package com.example.fauna.chat.model.dto;

import com.example.fauna.chat.model.enums.MessageStatus;
import jakarta.validation.constraints.NotNull;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class UpdateMessageStatusDTO {
    @NotNull
    private MessageStatus messageStatus;
}