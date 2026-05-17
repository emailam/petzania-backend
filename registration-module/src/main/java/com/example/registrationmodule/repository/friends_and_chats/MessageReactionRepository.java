package com.example.registrationmodule.repository.friends_and_chats;


import com.example.registrationmodule.model.entity.friends_and_chats.MessageReaction;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface MessageReactionRepository extends JpaRepository<MessageReaction, UUID> {
    Optional<MessageReaction> findByMessage_MessageIdAndUser_UserId(UUID messageId, UUID userId);
    List<MessageReaction> findByMessage_MessageId(UUID messageId);
}