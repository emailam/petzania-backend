package com.example.fauna.activity.model.dto;

import com.example.fauna.activity.model.enums.ActivityType;
import jakarta.validation.constraints.NotNull;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.UUID;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ShareActivityDTO {
    @NotNull
    private ActivityType type;

    // null for new pet
    private UUID matchId;
    // null for match / ended
    private UUID subjectPetId;
}
