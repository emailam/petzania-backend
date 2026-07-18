package com.example.fauna.partner.model.dto;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.UUID;

@Data
@AllArgsConstructor
@NoArgsConstructor
public class UpsertPartnerProfileDTO {

    @NotNull(message = "petId is required.")
    private UUID petId;

    @NotNull(message = "active is required.")
    private Boolean active;

    @Size(max = 255, message = "Bio must not exceed 255 characters.")
    private String bio;
}
