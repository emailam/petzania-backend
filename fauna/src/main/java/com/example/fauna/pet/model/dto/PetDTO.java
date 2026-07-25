package com.example.fauna.pet.model.dto;

import com.example.fauna.cloud.constant.CloudConstants;
import com.example.fauna._common.annotation.ValidEnum;
import com.example.fauna.pet.model.enums.PetSpecies;
import com.example.fauna.pet.model.enums.Gender;
import com.example.fauna.pet.validation.ValidBreedForSpecies;
import com.fasterxml.jackson.annotation.JsonProperty;
import jakarta.validation.constraints.*;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

@Data
@AllArgsConstructor
@NoArgsConstructor
@Builder
@ValidBreedForSpecies
public class PetDTO {
    @JsonProperty(access = JsonProperty.Access.READ_ONLY)
    private UUID petId;

    @NotBlank(message = "Name is required.")
    @Size(max = 50, message = "Name must not exceed 50 characters.")
    private String name;

    @Size(max = 255, message = "Description must not exceed 255 characters.")
    private String description;

    @NotNull(message = "Gender is required.")
    @ValidEnum(enumClass = Gender.class, message = "Invalid gender value.")
    private Gender gender;

    @NotNull(message = "Date of birth is required.")
    @Past(message = "Date of birth must be in the past.")
    private LocalDate dateOfBirth;

    @JsonProperty(access = JsonProperty.Access.READ_ONLY)
    private String age;

    @NotBlank(message = "Breed is required.")
    @Size(max = 64, message = "Breed must not exceed 64 characters.")
    private String breed;

    @NotNull(message = "Species is required.")
    @ValidEnum(enumClass = PetSpecies.class, message = "Invalid species value.")
    private PetSpecies species;

    @Builder.Default
    @JsonProperty(access = JsonProperty.Access.WRITE_ONLY)
    @Size(max = CloudConstants.MAX_VACCINE_RECORDS, message = "At most {max} vaccine media items.")
    private List<UUID> myVaccinesMediaIds = new ArrayList<>();

    @Builder.Default
    @JsonProperty(access = JsonProperty.Access.WRITE_ONLY)
    @Size(max = CloudConstants.MAX_PET_GALLERY_IMAGES, message = "At most {max} picture media items.")
    private List<UUID> myPicturesMediaIds = new ArrayList<>();

    @JsonProperty(access = JsonProperty.Access.READ_ONLY)
    @Builder.Default
    private List<String> myVaccinesURLs = new ArrayList<>();

    @JsonProperty(access = JsonProperty.Access.READ_ONLY)
    @Builder.Default
    private List<String> myPicturesURLs = new ArrayList<>();

    @JsonProperty(access = JsonProperty.Access.READ_ONLY)
    private UUID userId;

    @JsonProperty(access = JsonProperty.Access.READ_ONLY)
    private Instant createdAt;

    @JsonProperty(access = JsonProperty.Access.READ_ONLY)
    private Instant updatedAt;
}
