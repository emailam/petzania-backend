package com.example.fauna.chat.model.entity;

import com.example.fauna.chat.model.enums.MessageReact;
import com.example.fauna.chat.model.enums.MessageStatus;
import com.example.fauna.chat.persistence.MessageContentConverter;
import jakarta.persistence.*;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import lombok.ToString;
import org.hibernate.annotations.SQLDelete;
import org.hibernate.annotations.DynamicUpdate;
import org.hibernate.annotations.SQLRestriction;

import java.time.Instant;
import java.util.UUID;

@Entity
@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
@Table(name = "messages", indexes = {
        @Index(name = "idx_message_chat", columnList = "chat_id"),
        @Index(name = "idx_message_sender", columnList = "sender_id")
})
@DynamicUpdate
@SQLDelete(sql = "UPDATE messages SET deleted_at = now() WHERE message_id = ?")
@SQLRestriction("deleted_at IS NULL")
public class Message {

    @Id
    @GeneratedValue(strategy = GenerationType.AUTO)
    @Column(name = "message_id", nullable = false)
    private UUID messageId;

    @Column(name = "chat_id", nullable = false)
    private UUID chatId;

    @Column(name = "sender_id", nullable = false)
    private UUID senderId;

    /** Client-generated id for send idempotency (optional). */
    @Column(name = "client_message_id")
    private UUID clientMessageId;

    @Column(name = "content", columnDefinition = "TEXT")
    @Convert(converter = MessageContentConverter.class)
    @ToString.Exclude
    private String content;

    @Column(name = "media_id")
    private UUID mediaId;

    @Column(name = "sent_at", nullable = false)
    private Instant sentAt;

    @Column(name = "updated_at")
    private Instant updatedAt;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 20)
    @Builder.Default
    private MessageStatus status = MessageStatus.SENT;

    @Enumerated(EnumType.STRING)
    @Column(name = "reaction_type", length = 20)
    private MessageReact reaction;

    @Column(name = "is_file", nullable = false)
    private boolean isFile;

    @Column(name = "is_edited", nullable = false)
    @Builder.Default
    private boolean isEdited = false;

    @Column(name = "deleted_at")
    private Instant deletedAt;

    @PrePersist
    public void onSend() {
        if (this.sentAt == null) {
            this.sentAt = Instant.now();
        }
        this.updatedAt = this.sentAt;
    }

    @PreUpdate
    public void onUpdate() {
        this.updatedAt = Instant.now();
    }
}
