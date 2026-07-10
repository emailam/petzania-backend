package com.example.fauna.model.dto.pet;

import com.example.fauna.model.enumeration.Gender;
import com.example.fauna.constant.Constants;
import com.example.fauna.model.enumeration.PetSpecies;
import com.example.fauna.validator.ValidEnum;
import com.fasterxml.jackson.annotation.JsonProperty;
import jakarta.validation.constraints.*;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

@Data
@AllArgsConstructor
@NoArgsConstructor
@Builder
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
    @Size(max = 32, message = "Breed must not exceed 32 characters.")
    private String breed;

    @NotNull(message = "Species is required.")
    @ValidEnum(enumClass = PetSpecies.class, message = "Invalid species value.")
    private PetSpecies species;

    @Builder.Default
    @JsonProperty(access = JsonProperty.Access.WRITE_ONLY)
    @Size(max = Constants.MAX_VACCINE_RECORDS, message = "At most {max} vaccine media items.")
    private List<UUID> myVaccinesMediaIds = new ArrayList<>();

    @Builder.Default
    @JsonProperty(access = JsonProperty.Access.WRITE_ONLY)
    @Size(max = Constants.MAX_PET_GALLERY_IMAGES, message = "At most {max} picture media items.")
    private List<UUID> myPicturesMediaIds = new ArrayList<>();

    @JsonProperty(access = JsonProperty.Access.READ_ONLY)
    @Builder.Default
    private List<String> myVaccinesURLs = new ArrayList<>();

    @JsonProperty(access = JsonProperty.Access.READ_ONLY)
    @Builder.Default
    private List<String> myPicturesURLs = new ArrayList<>();

    @JsonProperty(access = JsonProperty.Access.READ_ONLY)
    private UUID userId;
}
