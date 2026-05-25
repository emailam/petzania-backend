package com.example.fauna.repository.friends_and_chats;


import com.example.fauna.model.entity.friends_and_chats.Message;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.UUID;

public interface MessageRepository extends JpaRepository<Message, UUID> {
    Page<Message> findByChat_ChatId(UUID chatId, Pageable pageable);
}