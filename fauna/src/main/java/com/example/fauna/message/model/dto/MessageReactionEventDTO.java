package com.example.fauna.message.model;

import com.example.fauna.notification.EventType;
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
