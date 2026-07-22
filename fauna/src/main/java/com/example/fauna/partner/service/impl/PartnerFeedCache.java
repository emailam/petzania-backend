package com.example.fauna.partner.service.impl;

import com.example.fauna.partner.repository.PetPartnerProfileRepository;
import lombok.AllArgsConstructor;
import org.springframework.cache.annotation.CacheEvict;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.UUID;

import static com.example.fauna._common.constant.CommonConstants.PARTNER_FEED_CACHE_NAME;

/**
 * Frozen matchmaking feed. The ranked candidate id list is computed once and cached per viewer
 * pet, so paging (and scroll up/down) stays stable until it expires or the user refreshes.
 * Kept as its own bean so the {@code @Cacheable}/{@code @CacheEvict} proxies actually apply
 * (self-invocation inside a service would bypass them).
 */
@Component
@AllArgsConstructor
public class PartnerFeedCache {

    private final PetPartnerProfileRepository partnerProfileRepository;

    @Cacheable(value = PARTNER_FEED_CACHE_NAME, key = "#viewerPetId")
    public List<UUID> rankedCandidateIds(UUID viewerPetId, UUID viewerUserId, String species,
                                         String gender, String breed, double viewerLat,
                                         double viewerLng, int viewerAgeYears, int maxKm,
                                         String viewerBio) {
        return partnerProfileRepository.findRankedCandidateIds(
                viewerPetId, viewerUserId, species, gender, breed, viewerLat, viewerLng,
                viewerAgeYears, maxKm, viewerBio);
    }

    @CacheEvict(value = PARTNER_FEED_CACHE_NAME, key = "#viewerPetId")
    public void evict(UUID viewerPetId) {
        // eviction handled by annotation
    }
}
