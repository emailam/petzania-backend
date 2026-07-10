package com.example.fauna.model.entity.adoption_and_breeding;

import com.example.fauna.model.enumeration.PetPostStatus;
import jakarta.persistence.*;
import lombok.*;
import org.hibernate.annotations.SQLDelete;
import org.hibernate.annotations.SQLRestriction;

import java.time.Instant;
import java.util.UUID;

@Entity
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
@Table(name = "pet_posts", indexes = {
        @Index(name = "idx_post_owner", columnList = "owner_id"),
        @Index(name = "idx_post_pet", columnList = "pet_id"),
        @Index(name = "idx_post_created", columnList = "created_at"),
        @Index(name = "idx_post_updated", columnList = "updated_at")
})
@EqualsAndHashCode(onlyExplicitlyIncluded = true)
@SQLDelete(sql = "UPDATE pet_posts SET deleted_at = now() WHERE post_id = ?")
@SQLRestriction("deleted_at IS NULL")
public class PetPost {

    @Id
    @GeneratedValue(strategy = GenerationType.AUTO)
    @EqualsAndHashCode.Include
    @Column(name = "post_id", nullable = false, updatable = false)
    private UUID postId;

    @Column(name = "owner_id", nullable = false)
    private UUID ownerId;

    @Column(name = "pet_id", nullable = false)
    private UUID petId;

    @Enumerated(EnumType.STRING)
    @Builder.Default
    @Column(name = "post_status", nullable = false, length = 20)
    private PetPostStatus postStatus = PetPostStatus.AVAILABLE;

    @Builder.Default
    @Column(name = "reacts", nullable = false)
    private int reacts = 0;

    @Column(name = "description", length = 2000)
    private String description;

    @Column(name = "latitude", nullable = false)
    @Builder.Default
    private Double latitude = 0.0;

    @Column(name = "longitude", nullable = false)
    @Builder.Default
    private Double longitude = 0.0;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "updated_at")
    private Instant updatedAt;

    @Column(name = "deleted_at")
    private Instant deletedAt;

    @PrePersist
    public void onCreate() {
        createdAt = Instant.now();
    }

    @PreUpdate
    public void onUpdate() {
        updatedAt = Instant.now();
    }
}
