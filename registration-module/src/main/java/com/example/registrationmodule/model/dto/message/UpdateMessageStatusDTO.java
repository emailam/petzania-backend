package com.example.registrationmodule.model.dto.message;

import com.example.registrationmodule.model.enumeration.MessageStatus;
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
public class UpdateMessageStatusDTO {
    @NotNull
    @ValidEnum(enumClass = MessageStatus.class)
    private MessageStatus messageStatus;
}