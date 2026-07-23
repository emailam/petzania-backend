package com.example.fauna.partner.service.impl;

import com.example.fauna.pet.repository.PetRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.MockitoAnnotations;

import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class PartnerFeedCacheTest {

    @Mock private PetRepository petRepository;
    @InjectMocks private PartnerFeedCache feedCache;

    private final UUID viewerPetId = UUID.randomUUID();
    private final UUID viewerUserId = UUID.randomUUID();

    @BeforeEach
    void setUp() {
        MockitoAnnotations.openMocks(this);
    }

    @Test
    void rankedCandidateIds_passesPageAsLimitAndOffset() {
        UUID candidate = UUID.randomUUID();
        when(petRepository.findRankedPartnerCandidateIds(
                eq(viewerPetId), eq(viewerUserId), eq("DOG"), eq("MALE"), eq("Labrador"),
                eq(30.0), eq(31.0), eq(2), eq(100), eq("friendly"), eq(20), eq(40)))
                .thenReturn(List.of(candidate));

        List<UUID> ids = feedCache.rankedCandidateIds(
                viewerPetId, viewerUserId, "DOG", "MALE", "Labrador",
                30.0, 31.0, 2, 100, "friendly", 2, 20);

        assertEquals(List.of(candidate), ids);
        // page 2, size 20 → LIMIT 20 OFFSET 40
        verify(petRepository).findRankedPartnerCandidateIds(
                viewerPetId, viewerUserId, "DOG", "MALE", "Labrador",
                30.0, 31.0, 2, 100, "friendly", 20, 40);
    }

    @Test
    void countCandidates_delegatesToRepository() {
        when(petRepository.countRankedPartnerCandidates(
                viewerPetId, viewerUserId, "DOG", "MALE", 30.0, 31.0, 100))
                .thenReturn(7L);

        assertEquals(7L, feedCache.countCandidates(
                viewerPetId, viewerUserId, "DOG", "MALE", 30.0, 31.0, 100));
    }
}
