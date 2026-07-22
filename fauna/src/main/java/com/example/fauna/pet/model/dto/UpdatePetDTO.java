package com.example.fauna.pet.model.dto;

import com.example.fauna.cloud.constant.CloudConstants;
import com.example.fauna._common.annotation.ValidEnum;
import com.example.fauna.pet.model.enums.Gender;
import com.example.fauna.pet.model.enums.PetSpecies;
import com.fasterxml.jackson.annotation.JsonProperty;
import jakarta.validation.constraints.Past;
import jakarta.validation.constraints.Size;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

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

    @Past(message = "Date of birth must be in the past.")
    private LocalDate dateOfBirth;

    @Size(max = 64, message = "Breed must not exceed 64 characters.")
    private String breed;

    @ValidEnum(enumClass = PetSpecies.class, message = "Invalid species value.")
    private PetSpecies species;

    @JsonProperty(access = JsonProperty.Access.WRITE_ONLY)
    @Size(max = CloudConstants.MAX_VACCINE_RECORDS, message = "At most {max} vaccine media items.")
    private List<UUID> myVaccinesMediaIds;

    @JsonProperty(access = JsonProperty.Access.WRITE_ONLY)
    @Size(max = CloudConstants.MAX_PET_GALLERY_IMAGES, message = "At most {max} picture media items.")
    private List<UUID> myPicturesMediaIds;
}
