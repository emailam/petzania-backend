package com.example.fauna.pet.model.entity;

import com.example.fauna.pet.model.enums.PetSpecies;
import com.example.fauna.pet.model.enums.Gender;
import jakarta.persistence.*;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.SQLDelete;
import org.hibernate.annotations.SQLRestriction;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

@AllArgsConstructor
@NoArgsConstructor
@Builder
@Data
@Entity
@Table(
        name = "pets",
        indexes = {
                @Index(name = "idx_pet_user", columnList = "user_id")
        }
)
@SQLDelete(sql = "UPDATE pets SET deleted_at = now() WHERE pet_id = ?")
@SQLRestriction("deleted_at IS NULL")
public class Pet {
    @Id
    @GeneratedValue(strategy = GenerationType.AUTO)
    @Column(name = "pet_id", nullable = false)
    private UUID petId;

    @Column(name = "name", length = 50, nullable = false)
    private String name;

    @Column(name = "description")
    private String description;

    @Enumerated(EnumType.STRING)
    @Column(name = "gender", nullable = false)
    private Gender gender;

    @Column(name = "date_of_birth", nullable = false)
    private LocalDate dateOfBirth;

    @Column(name = "breed", length = 32, nullable = false)
    private String breed;

    @Enumerated(EnumType.STRING)
    @Column(name = "species", length = 32, nullable = false)
    private PetSpecies species;

    @ElementCollection(fetch = FetchType.LAZY)
    @CollectionTable(name = "pets_vaccines_media_ids", joinColumns = @JoinColumn(name = "pet_id"))
    @Column(name = "vaccine_media_id")
    private List<UUID> myVaccinesMediaIds;

    @ElementCollection(fetch = FetchType.LAZY)
    @CollectionTable(name = "pets_pictures_media_ids", joinColumns = @JoinColumn(name = "pet_id"))
    @Column(name = "picture_media_id")
    @OrderColumn(name = "pictures_order")
    private List<UUID> myPicturesMediaIds;

    @Column(name = "user_id", nullable = false)
    private UUID userId;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    @Column(name = "updated_at")
    private Instant updatedAt;

    @Column(name = "deleted_at")
    private Instant deletedAt;

    @PrePersist
    void onCreate() {
        this.createdAt = Instant.now();
        this.updatedAt = this.createdAt;
    }

    @PreUpdate
    void onUpdate() {
        this.updatedAt = Instant.now();
    }
}
