package com.example.fauna.partner.service.impl;

import com.example.fauna.pet.repository.PetRepository;
import lombok.AllArgsConstructor;
import org.springframework.cache.annotation.CacheEvict;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.UUID;

import static com.example.fauna._common.constant.CommonConstants.PARTNER_FEED_CACHE_NAME;

/**
 * Frozen matchmaking feed. Ranked candidate ids cached per viewer pet until expiry or refresh.
 * Own bean so {@code @Cacheable}/{@code @CacheEvict} proxies apply.
 */
@Component
@AllArgsConstructor
public class PartnerFeedCache {

    private final PetRepository petRepository;

    @Cacheable(value = PARTNER_FEED_CACHE_NAME, key = "#viewerPetId")
    public List<UUID> rankedCandidateIds(UUID viewerPetId, UUID viewerUserId, String species,
                                         String gender, String breed, double viewerLat,
                                         double viewerLng, int viewerAgeYears, int maxKm,
                                         String viewerDescription) {
        return petRepository.findRankedPartnerCandidateIds(
                viewerPetId, viewerUserId, species, gender, breed, viewerLat, viewerLng,
                viewerAgeYears, maxKm, viewerDescription);
    }

    @CacheEvict(value = PARTNER_FEED_CACHE_NAME, key = "#viewerPetId")
    public void evict(UUID viewerPetId) {
        // eviction handled by annotation
    }
}
