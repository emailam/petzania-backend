package com.example.fauna.chat.service.contract;

import com.example.fauna.chat.model.entity.Message;
import com.example.fauna.chat.model.dto.MessageDTO;

public interface IMessageConversionService {
    MessageDTO mapToMessageDTO(Message message);
}
