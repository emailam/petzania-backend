package com.example.fauna.activity.model.dto;

import com.example.fauna.activity.model.enums.ActivityReactionType;
import com.example.fauna.activity.model.enums.ActivityType;
import com.example.fauna.pet.model.dto.PetDTO;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ActivityDTO {
    private UUID activityId;
    private ActivityType type;
    private ActivityAuthorDTO author;
    private PetDTO subjectPet;
    private PetDTO partnerPet;
    private ActivityAuthorDTO partnerOwner;
    private List<PetDTO> siblingPets;
    private Map<ActivityReactionType, Long> reactionCounts;
    private ActivityReactionType viewerReaction;
    private Instant createdAt;
}
