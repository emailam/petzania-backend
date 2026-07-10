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
@Table(name = "follows", indexes = {
        @Index(name = "idx_follow_followed", columnList = "followed_id"),
        @Index(name = "idx_follow_follower", columnList = "follower_id")
})
@SQLDelete(sql = "UPDATE follows SET deleted_at = now() WHERE id = ?")
@SQLRestriction("deleted_at IS NULL")
public class Follow {
    @Id
    @GeneratedValue(strategy = GenerationType.AUTO)
    private UUID id;

    @Column(name = "follower_id", nullable = false)
    private UUID followerId;

    @Column(name = "followed_id", nullable = false)
    private UUID followedId;

    @Column(name = "created_at")
    private Instant createdAt;

    @Column(name = "deleted_at")
    private Instant deletedAt;
}
