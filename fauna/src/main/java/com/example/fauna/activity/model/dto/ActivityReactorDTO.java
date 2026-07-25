package com.example.fauna.activity.model.dto;

import com.example.fauna.activity.model.enums.ActivityReactionType;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.Instant;
import java.util.UUID;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ActivityReactorDTO {
    private UUID userId;
    private String username;
    private String profilePictureURL;
    private ActivityReactionType reactionType;
    private Instant createdAt;
    private boolean followedByViewer;
}
