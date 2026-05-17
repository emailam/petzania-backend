package com.example.registrationmodule.model.entity.adoption_and_breeding;

import com.example.registrationmodule.model.enumeration.PetPostStatus;
import com.example.registrationmodule.model.enumeration.PetPostType;
import com.example.registrationmodule.model.entity.user_management.Pet;
import com.example.registrationmodule.model.entity.user_management.User;
import jakarta.persistence.*;
import lombok.*;
import org.hibernate.annotations.OnDelete;
import org.hibernate.annotations.OnDeleteAction;

import java.time.Instant;
import java.util.HashSet;
import java.util.Set;
import java.util.UUID;

@Entity
@Getter @Setter
@NoArgsConstructor @AllArgsConstructor @Builder
@Table(name = "pet_posts", indexes = {
        @Index(name = "idx_post_owner", columnList = "owner_id"),
        @Index(name = "idx_post_pet", columnList = "pet_id"),
        @Index(name = "idx_post_status", columnList = "post_status"),
        @Index(name = "idx_post_type", columnList = "post_type"),
        @Index(name = "idx_post_created", columnList = "created_at")
})
@EqualsAndHashCode(onlyExplicitlyIncluded = true)
public class PetPost {
    @Id
    @GeneratedValue(strategy = GenerationType.AUTO)
    @EqualsAndHashCode.Include
    @Column(name = "post_id", nullable = false, updatable = false)
    private UUID postId;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "owner_id", nullable = false)
    @OnDelete(action = OnDeleteAction.CASCADE)
    private User owner;

    @ManyToOne(fetch = FetchType.LAZY, optional = false, cascade = CascadeType.ALL)
    @JoinColumn(name = "pet_id", nullable = false)
    @OnDelete(action = OnDeleteAction.CASCADE)
    private Pet pet;

    @Enumerated(EnumType.STRING)
    @Builder.Default
    @Column(name = "post_status", nullable = false, length = 20)
    PetPostStatus postStatus = PetPostStatus.PENDING;

    @JoinTable(
            name = "pet_post_reactions",
            joinColumns = @JoinColumn(name = "post_id"),
            inverseJoinColumns = @JoinColumn(name = "user_id"),
            uniqueConstraints = @UniqueConstraint(columnNames = {"post_id", "user_id"})
    )   
    @ManyToMany(fetch = FetchType.EAGER)
    @OnDelete(action = OnDeleteAction.CASCADE)
    @Builder.Default
    private Set<User> reactedUsers = new HashSet<>();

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

    @Enumerated(EnumType.STRING)
    @Column(name = "post_type", nullable = false, length = 20)
    private PetPostType postType;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "updated_at")
    private Instant updatedAt;


    @Transient
    private long score;

    @PrePersist
    public void onCreate() {
        createdAt = Instant.now();
    }

    @PreUpdate
    public void onUpdate() {
        updatedAt = Instant.now();
    }
}
