package com.example.fauna.activity.model.dto;

import com.example.fauna.activity.model.enums.ActivityReactionType;
import com.example.fauna.activity.model.enums.ActivityType;
import com.example.fauna.pet.model.dto.PetDTO;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.Instant;
import java.util.Map;
import java.util.UUID;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ActivityDTO {
    private UUID activityId;
    private ActivityType type;
    private Instant createdAt;
    private ActivityAuthorDTO author;

    // new_pet and match/ended
    private PetDTO subjectPet;
    
    // match / ended (partner* null for NEW_PET)
    private PetDTO partnerPet;
    private ActivityAuthorDTO partnerOwner;

    // reactions
    private Map<ActivityReactionType, Long> reactionCounts;
    private ActivityReactionType viewerReaction;
}
