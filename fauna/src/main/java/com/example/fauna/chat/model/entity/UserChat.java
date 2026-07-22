package com.example.fauna.chat.model.entity;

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
@Table(name = "user_chats", indexes = {
        @Index(name = "idx_user", columnList = "user_id"),
        @Index(name = "idx_chat", columnList = "chat_id"),
        @Index(name = "idx_pinned", columnList = "pinned"),
        @Index(name = "idx_unread", columnList = "unread"),
        @Index(name = "idx_muted", columnList = "muted")
})
@SQLDelete(sql = "UPDATE user_chats SET deleted_at = now() WHERE user_chat_id = ?")
@SQLRestriction("deleted_at IS NULL")
public class UserChat {

    @Id
    @GeneratedValue(strategy = GenerationType.AUTO)
    @Column(name = "user_chat_id", nullable = false)
    private UUID userChatId;

    @Column(name = "chat_id", nullable = false)
    private UUID chatId;

    @Column(name = "user_id", nullable = false)
    private UUID userId;

    @Column(name = "pinned", nullable = false)
    @Builder.Default
    private Boolean pinned = false;

    @Column(name = "unread", nullable = false)
    @Builder.Default
    private Integer unread = 0;

    @Column(name = "muted", nullable = false)
    @Builder.Default
    private Boolean muted = false;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    @Column(name = "updated_at")
    private Instant updatedAt;

    @Column(name = "deleted_at")
    private Instant deletedAt;

    @PrePersist
    void onCreate() {
        if (createdAt == null) {
            createdAt = Instant.now();
        }
        updatedAt = createdAt;
    }

    @PreUpdate
    void onUpdate() {
        updatedAt = Instant.now();
    }
}
