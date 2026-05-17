package com.example.registrationmodule.model.dto.message;

import com.example.registrationmodule.model.enumeration.MessageReact;
import com.example.registrationmodule.validator.ValidEnum;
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