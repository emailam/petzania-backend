package com.example.fauna.model.dto.message;

import com.example.fauna.model.enumeration.MessageReact;
import com.example.fauna.validator.ValidEnum;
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