package com.example.fauna.chat.service.contract;

import com.example.fauna.chat.model.entity.Message;
import com.example.fauna.chat.model.dto.MessageDTO;
import com.example.fauna.chat.model.entity.MessageReaction;
import com.example.fauna.chat.model.dto.MessageReactionDTO;

public interface IMessageConversionService {
    MessageDTO mapToMessageDTO(Message message);
    MessageReactionDTO mapToMessageReactionDTO(MessageReaction messageReaction);

}
