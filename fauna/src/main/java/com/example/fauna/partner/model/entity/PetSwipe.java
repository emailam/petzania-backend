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
        name = "pet_swipes",
        uniqueConstraints = @UniqueConstraint(name = "uc_pet_swipe_pair", columnNames = {"from_pet_id", "to_pet_id"}),
        indexes = {
                @Index(name = "idx_pet_swipe_from", columnList = "from_pet_id"),
                @Index(name = "idx_pet_swipe_reciprocal", columnList = "to_pet_id, from_pet_id, liked")
        }
)
public class PetSwipe {
    @Id
    @GeneratedValue(strategy = GenerationType.AUTO)
    @Column(name = "id", nullable = false)
    private UUID id;

    @Column(name = "from_pet_id", nullable = false)
    private UUID fromPetId;

    @Column(name = "to_pet_id", nullable = false)
    private UUID toPetId;

    @Column(name = "liked", nullable = false)
    private boolean liked;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    @PrePersist
    void onCreate() {
        this.createdAt = Instant.now();
    }
}
