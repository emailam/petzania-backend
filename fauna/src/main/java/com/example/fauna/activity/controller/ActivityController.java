package com.example.fauna.activity.controller;

import com.example.fauna._common.annotation.RateLimit;
import com.example.fauna._common.util.SecurityUtils;
import com.example.fauna.activity.model.dto.ActivityDTO;
import com.example.fauna.activity.model.dto.ActivityReactorDTO;
import com.example.fauna.activity.model.dto.ShareActivityDTO;
import com.example.fauna.activity.model.dto.UpdateActivityReactionDTO;
import com.example.fauna.activity.service.contract.IActivityService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.AllArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.UUID;

@AllArgsConstructor
@RestController
@RequestMapping("/api/activities")
@Tag(name = "Activity", description = "Opt-in activity posts and following feed")
public class ActivityController {

    private final IActivityService activityService;

    @Operation(summary = "Share an activity (matched, relationship ended, or new pet)")
    @PostMapping("/share")
    @RateLimit
    public ResponseEntity<ActivityDTO> share(@Valid @RequestBody ShareActivityDTO dto) {
        UUID userId = SecurityUtils.getCurrentUser().getUserId();
        return ResponseEntity.status(HttpStatus.CREATED).body(activityService.share(userId, dto));
    }

    @Operation(summary = "Delete your activity")
    @DeleteMapping("/{activityId}")
    @RateLimit
    public ResponseEntity<Void> delete(@PathVariable UUID activityId) {
        UUID userId = SecurityUtils.getCurrentUser().getUserId();
        activityService.delete(userId, activityId);
        return ResponseEntity.noContent().build();
    }

    @Operation(summary = "Following-only activity feed")
    @GetMapping("/feed")
    @RateLimit
    public ResponseEntity<Page<ActivityDTO>> getFeed(
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "10") int size) {
        UUID userId = SecurityUtils.getCurrentUser().getUserId();
        return ResponseEntity.ok(activityService.getFeed(userId, page, size));
    }

    @Operation(summary = "List your activities")
    @GetMapping("/my-activities")
    @RateLimit
    public ResponseEntity<Page<ActivityDTO>> getMyActivities(
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "10") int size) {
        UUID userId = SecurityUtils.getCurrentUser().getUserId();
        return ResponseEntity.ok(activityService.getMyActivities(userId, page, size));
    }

    @Operation(summary = "React to an activity")
    @PutMapping("/{activityId}/reactions")
    @RateLimit
    public ResponseEntity<ActivityDTO> react(
            @PathVariable UUID activityId,
            @Valid @RequestBody UpdateActivityReactionDTO dto) {
        UUID userId = SecurityUtils.getCurrentUser().getUserId();
        return ResponseEntity.ok(activityService.react(userId, activityId, dto.getReactionType()));
    }

    @Operation(summary = "Remove your reaction from an activity")
    @DeleteMapping("/{activityId}/reactions")
    @RateLimit
    public ResponseEntity<Void> removeReaction(@PathVariable UUID activityId) {
        UUID userId = SecurityUtils.getCurrentUser().getUserId();
        activityService.removeReaction(userId, activityId);
        return ResponseEntity.noContent().build();
    }

    @Operation(summary = "List reactors (followed users first)")
    @GetMapping("/{activityId}/reactions")
    @RateLimit
    public ResponseEntity<Page<ActivityReactorDTO>> getReactors(
            @PathVariable UUID activityId,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        UUID userId = SecurityUtils.getCurrentUser().getUserId();
        return ResponseEntity.ok(activityService.getReactors(userId, activityId, page, size));
    }
}
