package com.example.fauna.chat.model.dto;

import com.example.fauna._common.annotation.ValidEnum;
import com.example.fauna.chat.model.enums.MessageReact;
import jakarta.validation.constraints.NotNull;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class UpdateMessageReactDTO {
    @NotNull
    @ValidEnum(enumClass = MessageReact.class)
    private MessageReact messageReact;
}