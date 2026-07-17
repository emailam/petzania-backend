package com.example.fauna.message.service;

import com.example.fauna.message.model.Message;
import com.example.fauna.message.model.MessageDTO;
import com.example.fauna.message.model.MessageReaction;
import com.example.fauna.message.model.MessageReactionDTO;

public interface IMessageConversionService {
    MessageDTO mapToMessageDTO(Message message);
    MessageReactionDTO mapToMessageReactionDTO(MessageReaction messageReaction);

}
