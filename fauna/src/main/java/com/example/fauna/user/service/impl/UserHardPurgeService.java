package com.example.fauna.user.service.impl;

import com.example.fauna.user.repository.UserHardPurgeRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class UserHardPurgeService {

    private final UserHardPurgeRepository purgeRepository;

    public List<UUID> findEligibleUserIds(Instant cutoff, UUID afterUserId, int limit) {
        return purgeRepository.findEligibleUserIds(cutoff, afterUserId, limit);
    }

    /**
     * Purges exactly one account in its own transaction. A concurrent purge or an
     * account that is no longer eligible becomes a harmless no-op.
     */
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public boolean purgeOne(UUID userId, Instant cutoff) {
        if (!purgeRepository.lockIfEligible(userId, cutoff)) {
            return false;
        }

        purgeRepository.deleteRelatedData(userId);
        int deletedUsers = purgeRepository.deleteEligibleUser(userId, cutoff);
        if (deletedUsers != 1) {
            throw new IllegalStateException("Eligible user was not hard-deleted");
        }
        return true;
    }
}
