package com.example.registrationmodule.model.dto.message;

import com.example.registrationmodule.model.enumeration.EventType;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class MessageReactionEventDTO {
    MessageReactionDTO messageReactionDTO;
    EventType eventType;
}
