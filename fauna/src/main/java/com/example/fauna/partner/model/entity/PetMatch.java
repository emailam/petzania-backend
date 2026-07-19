package com.example.fauna.partner.model.entity;

import jakarta.persistence.*;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.Instant;
import java.util.UUID;

@AllArgsConstructor
@NoArgsConstructor
@Builder
@Data
@Entity
@Table(
        name = "pet_matches",
        indexes = {
                @Index(name = "idx_pet_match_a", columnList = "pet_a_id"),
                @Index(name = "idx_pet_match_b", columnList = "pet_b_id")
        }
)
public class PetMatch {
    @Id
    @GeneratedValue(strategy = GenerationType.AUTO)
    @Column(name = "id", nullable = false)
    private UUID id;

    @Column(name = "pet_a_id", nullable = false)
    private UUID petAId;

    @Column(name = "pet_b_id", nullable = false)
    private UUID petBId;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    @Column(name = "ended_at")
    private Instant endedAt;

    @Column(name = "deleted_at")
    private Instant deletedAt;

    @PrePersist
    void onCreate() {
        if (createdAt == null) {
            this.createdAt = Instant.now();
        }
    }

    public boolean isActive() {
        return endedAt == null;
    }
}
