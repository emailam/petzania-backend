package com.example.fauna.partner.model.entity;

import com.example.fauna.partner.model.enums.PartnerRequestStatus;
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
@Table(name = "pet_partner_requests", indexes = {
        @Index(name = "idx_partner_request_to_pending", columnList = "to_owner_id, status"),
        @Index(name = "idx_partner_request_from_pending", columnList = "from_owner_id, status"),
        @Index(name = "idx_partner_request_pets", columnList = "from_pet_id, to_pet_id")
})
public class PetPartnerRequest {

    @Id
    @GeneratedValue(strategy = GenerationType.AUTO)
    @Column(name = "id", nullable = false)
    private UUID id;

    @Column(name = "from_pet_id", nullable = false)
    private UUID fromPetId;

    @Column(name = "to_pet_id", nullable = false)
    private UUID toPetId;

    @Column(name = "from_owner_id", nullable = false)
    private UUID fromOwnerId;

    @Column(name = "to_owner_id", nullable = false)
    private UUID toOwnerId;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 20)
    private PartnerRequestStatus status;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    @PrePersist
    void onCreate() {
        if (createdAt == null) {
            createdAt = Instant.now();
        }
        if (status == null) {
            status = PartnerRequestStatus.PENDING;
        }
    }
}
