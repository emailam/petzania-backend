package com.example.fauna.partner.model.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.Instant;
import java.util.UUID;

@Data
@Builder
@AllArgsConstructor
@NoArgsConstructor
public class PartnerProfileDTO {
    private UUID id;
    private UUID petId;
    private boolean active;
    private String bio;
    private Instant createdAt;
    private Instant updatedAt;
}
