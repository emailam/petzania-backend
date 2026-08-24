package com.example.fauna.demo;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.cache.Cache;
import org.springframework.cache.CacheManager;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

import static com.example.fauna._common.constant.CommonConstants.PARTNER_FEED_CACHE_NAME;
import static com.example.fauna._common.constant.CommonConstants.PETS_CACHE_NAME;
import static com.example.fauna._common.constant.CommonConstants.USER_CORE_CACHE_NAME;

@RestController
@RequestMapping("/api/demo")
@RequiredArgsConstructor
@Tag(name = "Demo data", description = "Super-admin staging data tools")
public class DemoDataSeedController {

    private final DemoDataSeedService seedService;
    private final DemoDataImageService imageService;
    private final CacheManager cacheManager;

    @Operation(summary = "Seed the reusable demo world", description = "Super admin only. Safe to call repeatedly.")
    @PostMapping("/seed")
    public ResponseEntity<DemoDataSeedResponse> seed() {
        try {
            DemoDataSeedService.SeedSummary dataSummary = seedService.seed();
            DemoDataImageService.ImageSeedSummary imageSummary = imageService.seedMissingImages();

            return ResponseEntity.ok(new DemoDataSeedResponse(
                    dataSummary.skipped(),
                    imageSummary.profilePicturesAdded(),
                    imageSummary.petPicturesAdded(),
                    dataSummary.counts()));
        } finally {
            clearDataCaches();
        }
    }

    private void clearDataCaches() {
        clearCache(PETS_CACHE_NAME);
        clearCache(USER_CORE_CACHE_NAME);
        clearCache(PARTNER_FEED_CACHE_NAME);
    }

    private void clearCache(String cacheName) {
        Cache cache = cacheManager.getCache(cacheName);
        if (cache != null) {
            cache.clear();
        }
    }

    public record DemoDataSeedResponse(
            boolean dataSkipped,
            int profilePicturesAdded,
            int petPicturesAdded,
            Map<String, Integer> counts) {
    }
}
