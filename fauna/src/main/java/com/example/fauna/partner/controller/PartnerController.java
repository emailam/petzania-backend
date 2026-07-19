package com.example.fauna.partner.controller;

import com.example.fauna._common.annotation.RateLimit;
import com.example.fauna._common.util.SecurityUtils;
import com.example.fauna.partner.model.dto.CreatePartnerRequestDTO;
import com.example.fauna.partner.model.dto.PartnerCandidateDTO;
import com.example.fauna.partner.model.dto.PartnerProfileDTO;
import com.example.fauna.partner.model.dto.PartnerRequestDTO;
import com.example.fauna.partner.model.dto.PetMatchDTO;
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
@Tag(name = "Partner", description = "Endpoints for finding a partner for your pet")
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

    @Operation(summary = "Ranked suggestions of candidate partners for one of your pets")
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

    @Operation(summary = "Send a partner request from one of your pets to another pet")
    @PostMapping("/requests")
    @RateLimit
    public ResponseEntity<PartnerRequestDTO> createRequest(@Valid @RequestBody CreatePartnerRequestDTO dto) {
        UUID userId = SecurityUtils.getCurrentUser().getUserId();
        return ResponseEntity.status(HttpStatus.CREATED).body(matchmakingService.createRequest(userId, dto));
    }

    @Operation(summary = "Accept an incoming partner request")
    @PostMapping("/requests/{id}/accept")
    @RateLimit
    public ResponseEntity<PartnerRequestDTO> acceptRequest(@PathVariable("id") UUID id) {
        UUID userId = SecurityUtils.getCurrentUser().getUserId();
        return ResponseEntity.ok(matchmakingService.acceptRequest(userId, id));
    }

    @Operation(summary = "Reject an incoming partner request")
    @PostMapping("/requests/{id}/reject")
    @RateLimit
    public ResponseEntity<PartnerRequestDTO> rejectRequest(@PathVariable("id") UUID id) {
        UUID userId = SecurityUtils.getCurrentUser().getUserId();
        return ResponseEntity.ok(matchmakingService.rejectRequest(userId, id));
    }

    @Operation(summary = "Cancel an outgoing partner request")
    @DeleteMapping("/requests/{id}")
    @RateLimit
    public ResponseEntity<Void> cancelRequest(@PathVariable("id") UUID id) {
        UUID userId = SecurityUtils.getCurrentUser().getUserId();
        matchmakingService.cancelRequest(userId, id);
        return ResponseEntity.noContent().build();
    }

    @Operation(summary = "List pending incoming partner requests")
    @GetMapping("/requests/incoming")
    @RateLimit
    public ResponseEntity<List<PartnerRequestDTO>> getIncomingRequests() {
        UUID userId = SecurityUtils.getCurrentUser().getUserId();
        return ResponseEntity.ok(matchmakingService.getIncomingRequests(userId));
    }

    @Operation(summary = "List pending outgoing partner requests")
    @GetMapping("/requests/outgoing")
    @RateLimit
    public ResponseEntity<List<PartnerRequestDTO>> getOutgoingRequests() {
        UUID userId = SecurityUtils.getCurrentUser().getUserId();
        return ResponseEntity.ok(matchmakingService.getOutgoingRequests(userId));
    }

    @Operation(summary = "List a pet's active matches")
    @GetMapping("/matches")
    @RateLimit
    public ResponseEntity<List<PetMatchDTO>> getMatches(@RequestParam("petId") UUID petId) {
        UUID userId = SecurityUtils.getCurrentUser().getUserId();
        return ResponseEntity.ok(matchmakingService.getMatches(userId, petId));
    }

    @Operation(summary = "End an active pet partnership")
    @PostMapping("/matches/{id}/end")
    @RateLimit
    public ResponseEntity<PetMatchDTO> endMatch(@PathVariable("id") UUID id) {
        UUID userId = SecurityUtils.getCurrentUser().getUserId();
        return ResponseEntity.ok(matchmakingService.endMatch(userId, id));
    }
}
