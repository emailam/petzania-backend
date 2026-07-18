package com.example.fauna.partner.model.dto;

import jakarta.validation.constraints.NotNull;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.UUID;

@Data
@AllArgsConstructor
@NoArgsConstructor
public class SwipeRequestDTO {

    @NotNull(message = "fromPetId is required.")
    private UUID fromPetId;

    @NotNull(message = "toPetId is required.")
    private UUID toPetId;

    @NotNull(message = "liked is required.")
    private Boolean liked;
}
