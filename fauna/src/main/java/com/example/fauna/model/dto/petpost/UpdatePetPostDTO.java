package com.example.fauna.model.dto.petpost;

import com.example.fauna.model.enumeration.PetPostStatus;
import com.example.fauna.validator.ValidEnum;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Size;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class UpdatePetPostDTO {
    @Size(max = 1000, message = "Description must be at most 1000 characters.")
    private String description;

    @DecimalMin(value = "-90.0", message = "Latitude must be ≥ -90.0")
    @DecimalMax(value = "90.0", message = "Latitude must be ≤ 90.0")
    private Double latitude;

    @DecimalMin(value = "-180.0", message = "Longitude must be ≥ -180.0")
    @DecimalMax(value = "180.0", message = "Longitude must be ≤ 180.0")
    private Double longitude;

    @ValidEnum(enumClass = PetPostStatus.class, message = "Invalid post status.")
    private PetPostStatus postStatus;
}
