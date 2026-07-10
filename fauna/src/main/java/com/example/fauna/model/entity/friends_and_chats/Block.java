package com.example.fauna.model.entity.friends_and_chats;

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
@AllArgsConstructor
@NoArgsConstructor
@Builder
@Data
@Table(name = "blocks", indexes = {
        @Index(name = "idx_block_blocker_blocked", columnList = "blocker_id, blocked_id"),
        @Index(name = "idx_blocked_users", columnList = "blocker_id")
})
@SQLDelete(sql = "UPDATE blocks SET deleted_at = now() WHERE block_id = ?")
@SQLRestriction("deleted_at IS NULL")
public class Block {
    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID blockId;

    @Column(name = "blocker_id", nullable = false)
    private UUID blockerId;

    @Column(name = "blocked_id", nullable = false)
    private UUID blockedId;

    @Column(name = "created_at")
    private Instant createdAt;

    @Column(name = "deleted_at")
    private Instant deletedAt;
}
