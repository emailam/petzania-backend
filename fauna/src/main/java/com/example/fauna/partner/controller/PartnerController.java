package com.example.fauna.partner.controller;

import com.example.fauna._common.annotation.RateLimit;
import com.example.fauna._common.util.SecurityUtils;
import com.example.fauna.partner.model.dto.PartnerCandidateDTO;
import com.example.fauna.partner.model.dto.PartnerProfileDTO;
import com.example.fauna.partner.model.dto.PetMatchDTO;
import com.example.fauna.partner.model.dto.SwipeRequestDTO;
import com.example.fauna.partner.model.dto.SwipeResultDTO;
import com.example.fauna.partner.model.dto.UpsertPartnerProfileDTO;
import com.example.fauna.partner.service.contract.IMatchmakingService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.AllArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.UUID;

@AllArgsConstructor
@RestController
@RequestMapping("api/partner")
@Tag(name = "Partner", description = "Endpoints for finding a partner for your pet (matchmaking)")
public class PartnerController {

    private final IMatchmakingService matchmakingService;

    @Operation(summary = "Opt a pet in to matchmaking (create or update its partner profile)")
    @PutMapping("/profile")
    @RateLimit
    public ResponseEntity<PartnerProfileDTO> upsertProfile(@Valid @RequestBody UpsertPartnerProfileDTO dto) {
        UUID userId = SecurityUtils.getCurrentUser().getUserId();
        return ResponseEntity.ok(matchmakingService.upsertProfile(userId, dto));
    }

    @Operation(summary = "Opt a pet out of matchmaking")
    @DeleteMapping("/profile/{petId}")
    @RateLimit
    public ResponseEntity<Void> deactivateProfile(@PathVariable("petId") UUID petId) {
        UUID userId = SecurityUtils.getCurrentUser().getUserId();
        matchmakingService.deactivateProfile(userId, petId);
        return ResponseEntity.noContent().build();
    }

    @Operation(summary = "Ranked feed of candidate partners for one of your pets")
    @GetMapping("/feed")
    @RateLimit
    public ResponseEntity<Page<PartnerCandidateDTO>> getFeed(
            @RequestParam("petId") UUID petId,
            @RequestParam(value = "page", defaultValue = "0") int page,
            @RequestParam(value = "size", defaultValue = "20") int size,
            @RequestParam(value = "refresh", defaultValue = "false") boolean refresh) {
        UUID userId = SecurityUtils.getCurrentUser().getUserId();
        return ResponseEntity.ok(matchmakingService.getFeed(userId, petId, page, size, refresh));
    }

    @Operation(summary = "Like or pass a candidate pet; a mutual like creates a match and opens a chat")
    @PostMapping("/swipe")
    @RateLimit
    public ResponseEntity<SwipeResultDTO> swipe(@Valid @RequestBody SwipeRequestDTO dto) {
        UUID userId = SecurityUtils.getCurrentUser().getUserId();
        return ResponseEntity.ok(matchmakingService.swipe(userId, dto));
    }

    @Operation(summary = "List a pet's matches")
    @GetMapping("/matches")
    @RateLimit
    public ResponseEntity<List<PetMatchDTO>> getMatches(@RequestParam("petId") UUID petId) {
        UUID userId = SecurityUtils.getCurrentUser().getUserId();
        return ResponseEntity.ok(matchmakingService.getMatches(userId, petId));
    }
}
