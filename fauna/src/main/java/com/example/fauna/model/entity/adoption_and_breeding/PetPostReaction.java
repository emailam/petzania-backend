package com.example.fauna.model.entity.adoption_and_breeding;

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
@Table(
        name = "pet_post_reactions",
        uniqueConstraints = @UniqueConstraint(columnNames = {"post_id", "user_id"}),
        indexes = {
                @Index(name = "idx_pet_post_reaction_post", columnList = "post_id"),
                @Index(name = "idx_pet_post_reaction_user", columnList = "user_id")
        }
)
@SQLDelete(sql = "UPDATE pet_post_reactions SET deleted_at = now() WHERE pet_post_reaction_id = ?")
@SQLRestriction("deleted_at IS NULL")
public class PetPostReaction {

    @Id
    @GeneratedValue(strategy = GenerationType.AUTO)
    @Column(name = "pet_post_reaction_id", nullable = false)
    private UUID petPostReactionId;

    @Column(name = "post_id", nullable = false)
    private UUID postId;

    @Column(name = "user_id", nullable = false)
    private UUID userId;

    @Column(name = "deleted_at")
    private Instant deletedAt;
}
