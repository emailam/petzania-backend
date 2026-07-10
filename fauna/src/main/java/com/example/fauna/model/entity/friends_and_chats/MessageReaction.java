package com.example.fauna.model.entity.friends_and_chats;

import com.example.fauna.model.enumeration.MessageReact;
import jakarta.persistence.*;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.SQLDelete;
import org.hibernate.annotations.SQLRestriction;

import java.time.Instant;
import java.util.UUID;

@Entity
@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
@Table(name = "message_reactions", indexes = {
        @Index(name = "idx_reaction_message", columnList = "message_id"),
        @Index(name = "idx_reaction_user", columnList = "user_id")
}, uniqueConstraints = @UniqueConstraint(columnNames = "message_id"))
@SQLDelete(sql = "UPDATE message_reactions SET deleted_at = now() WHERE message_reaction_id = ?")
@SQLRestriction("deleted_at IS NULL")
public class MessageReaction {

    @Id
    @GeneratedValue(strategy = GenerationType.AUTO)
    @Column(name = "message_reaction_id", nullable = false)
    private UUID messageReactionId;

    @Column(name = "user_id", nullable = false)
    private UUID userId;

    @Column(name = "message_id", nullable = false)
    private UUID messageId;

    @Enumerated(EnumType.STRING)
    @Column(name = "reaction_type", nullable = false)
    private MessageReact reactionType;

    @Column(name = "deleted_at")
    private Instant deletedAt;
}
