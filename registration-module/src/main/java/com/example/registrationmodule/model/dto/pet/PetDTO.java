package com.example.registrationmodule.model.dto.pet;

import com.example.registrationmodule.model.enumeration.Gender;
import com.example.registrationmodule.model.enumeration.PetSpecies;
import com.example.registrationmodule.validator.ValidEnum;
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
    @Size(max = 50, message = "At most 50 vaccine URLs.")
    private List<@NotBlank @Pattern(
            regexp = "https?://.*",
            message = "Each vaccine URL must be a valid HTTP/HTTPS URL"
    ) String> myVaccinesURLs = new ArrayList<>();

    @Builder.Default
    @Size(max = 150, message = "At most 150 picture URLs.")
    private List<@NotBlank @Pattern(
            regexp = "https?://.*",
            message = "Each picture URL must be a valid HTTP/HTTPS URL"
    ) String> myPicturesURLs = new ArrayList<>();

    @JsonProperty(access = JsonProperty.Access.READ_ONLY)
    private UUID userId;
}
