package com.example.fauna.partner.model.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@Builder
@AllArgsConstructor
@NoArgsConstructor
public class SwipeResultDTO {
    private boolean matched;
    private PetMatchDTO match;
}
