package com.example.fauna.partner.repository;

import com.example.fauna.partner.model.entity.PetPartnerRequest;
import com.example.fauna.partner.model.enums.PartnerRequestStatus;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Collection;
import java.util.Optional;
import java.util.UUID;

public interface PetPartnerRequestRepository extends JpaRepository<PetPartnerRequest, UUID> {

    interface RequestPetIds {
        UUID getFromPetId();

        UUID getToPetId();
    }

    @Query("SELECT r.fromPetId AS fromPetId, r.toPetId AS toPetId FROM PetPartnerRequest r WHERE r.id = :id")
    Optional<RequestPetIds> findPetIdsById(@Param("id") UUID id);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT r FROM PetPartnerRequest r WHERE r.id = :id")
    Optional<PetPartnerRequest> findByIdForUpdate(@Param("id") UUID id);

    boolean existsByFromPetIdAndToPetIdAndStatus(UUID fromPetId, UUID toPetId, PartnerRequestStatus status);

    @Modifying(flushAutomatically = true)
    @Query("""
            UPDATE PetPartnerRequest r
            SET r.status = com.example.fauna.partner.model.enums.PartnerRequestStatus.CANCELLED
            WHERE r.status = com.example.fauna.partner.model.enums.PartnerRequestStatus.PENDING
              AND r.id <> :acceptedId
              AND (r.fromPetId IN :petIds OR r.toPetId IN :petIds)
            """)
    int cancelOtherPendingForPets(@Param("acceptedId") UUID acceptedId, @Param("petIds") Collection<UUID> petIds);

    /**
     * Cancels every pending request involving any of the given pets. Used on soft-delete so the
     * surviving partner is not left with dangling pending requests.
     */
    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("""
            UPDATE PetPartnerRequest r
            SET r.status = com.example.fauna.partner.model.enums.PartnerRequestStatus.CANCELLED
            WHERE r.status = com.example.fauna.partner.model.enums.PartnerRequestStatus.PENDING
              AND (r.fromPetId IN :petIds OR r.toPetId IN :petIds)
            """)
    int cancelPendingForPets(@Param("petIds") Collection<UUID> petIds);

    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("""
            UPDATE PetPartnerRequest r
            SET r.status = com.example.fauna.partner.model.enums.PartnerRequestStatus.CANCELLED
            WHERE r.status = com.example.fauna.partner.model.enums.PartnerRequestStatus.PENDING
              AND ((r.fromOwnerId = :a AND r.toOwnerId = :b) OR (r.fromOwnerId = :b AND r.toOwnerId = :a))
            """)
    int cancelPendingBetweenOwners(@Param("a") UUID a, @Param("b") UUID b);
}
