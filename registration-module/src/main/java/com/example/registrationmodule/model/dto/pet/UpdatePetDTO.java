package com.example.registrationmodule.model.dto.pet;

import com.example.registrationmodule.model.enumeration.Gender;
import com.example.registrationmodule.model.enumeration.PetSpecies;
import com.example.registrationmodule.validator.ValidEnum;
import jakarta.persistence.AssociationOverride;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDate;
import java.util.List;

@Data
@Builder
@AllArgsConstructor
@NoArgsConstructor
public class UpdatePetDTO {
    @Size(max = 50, message = "Name must not exceed 50 characters.")
    private String name;

    @Size(max = 255, message = "Description must not exceed 255 characters.")
    private String description;

    @ValidEnum(enumClass = Gender.class, message = "Invalid gender value.")
    private Gender gender;

    private LocalDate dateOfBirth;

    @Size(max = 32, message = "Breed must not exceed 32 characters.")
    private String breed;

    @ValidEnum(enumClass = PetSpecies.class, message = "Invalid species value.")
    private PetSpecies species; // cat or dog,..

    @Size(max = 100, message = "At most 50 vaccine URLs.")
    private List<@NotBlank @Pattern(
            regexp = "https?://.*",
            message = "Each vaccine URL must be a valid HTTP/HTTPS URL"
    ) String> myVaccinesURLs;

    @Size(max = 100, message = "At most 150 picture URLs.")
    private List<@NotBlank @Pattern(
            regexp = "https?://.*",
            message = "Each picture URL must be a valid HTTP/HTTPS URL"
    ) String> myPicturesURLs;

}
