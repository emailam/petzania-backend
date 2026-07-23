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
 * Page-scoped matchmaking feed. One ranked page of candidate ids cached per viewer pet + page + size.
 * Own bean so {@code @Cacheable}/{@code @CacheEvict} proxies apply.
 */
@Component
@AllArgsConstructor
public class PartnerFeedCache {

    private final PetRepository petRepository;

    @Cacheable(value = PARTNER_FEED_CACHE_NAME, key = "#viewerPetId + ':' + #page + ':' + #size")
    public List<UUID> rankedCandidateIds(UUID viewerPetId, UUID viewerUserId, String species,
                                         String gender, String breed, double viewerLat,
                                         double viewerLng, int viewerAgeYears, int maxKm,
                                         String viewerDescription, int page, int size) {
        return petRepository.findRankedPartnerCandidateIds(
                viewerPetId, viewerUserId, species, gender, breed, viewerLat, viewerLng,
                viewerAgeYears, maxKm, viewerDescription, size, page * size);
    }

    public long countCandidates(UUID viewerPetId, UUID viewerUserId, String species, String gender,
                                double viewerLat, double viewerLng, int maxKm) {
        return petRepository.countRankedPartnerCandidates(
                viewerPetId, viewerUserId, species, gender, viewerLat, viewerLng, maxKm);
    }

    // Page keys are viewerPetId:page:size — annotation can't target one pet's pages; clear all (60s TTL).
    @CacheEvict(value = PARTNER_FEED_CACHE_NAME, allEntries = true)
    public void evict(UUID viewerPetId) {
        // eviction handled by annotation
    }

    @CacheEvict(value = PARTNER_FEED_CACHE_NAME, allEntries = true)
    public void evictAll() {
        // eviction handled by annotation
    }
}
