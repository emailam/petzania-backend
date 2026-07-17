package com.example.fauna.message.model;

import com.example.fauna._common.ValidEnum;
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