package com.example.fauna.chat.model.dto;

import com.example.fauna.chat.model.enums.MessageEvent;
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
    MessageEvent messageEvent;
}
