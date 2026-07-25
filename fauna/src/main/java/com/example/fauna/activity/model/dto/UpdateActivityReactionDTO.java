package com.example.fauna.activity.model.dto;

import com.example.fauna._common.annotation.ValidEnum;
import com.example.fauna.activity.model.enums.ActivityReactionType;
import jakarta.validation.constraints.NotNull;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class UpdateActivityReactionDTO {
    @NotNull
    @ValidEnum(enumClass = ActivityReactionType.class)
    private ActivityReactionType reactionType;
}
