package com.example.fauna.partner.model.dto;

import jakarta.validation.constraints.NotNull;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.UUID;

@Data
@Builder
@AllArgsConstructor
@NoArgsConstructor
public class CreatePartnerRequestDTO {
    @NotNull
    private UUID fromPetId;
    @NotNull
    private UUID toPetId;
}
