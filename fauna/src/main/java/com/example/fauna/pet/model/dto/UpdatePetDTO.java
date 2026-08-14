package com.example.fauna.pet.model.dto;

import com.example.fauna.cloud.constant.CloudConstants;
import com.example.fauna.pet.model.enums.Gender;
import com.example.fauna.pet.model.enums.PetSpecies;
import jakarta.validation.constraints.PastOrPresent;
import jakarta.validation.constraints.Pattern;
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

    @Pattern(regexp = "(?s).*\\S.*", message = "Name must not be blank.")
    @Size(max = 50, message = "Name must not exceed 50 characters.")
    private String name;

    @Size(max = 255, message = "Description must not exceed 255 characters.")
    private String description;

    private Gender gender;

    @PastOrPresent(message = "Date of birth cannot be in the future.")
    private LocalDate dateOfBirth;

    @Pattern(regexp = "(?s).*\\S.*", message = "Breed must not be blank.")
    @Size(max = 32, message = "Breed must not exceed 32 characters.")
    private String breed;

    private PetSpecies species;

    @Size(max = CloudConstants.MAX_VACCINE_RECORDS, message = "At most {max} vaccine media items.")
    private List<UUID> myVaccinesMediaIds;

    @Size(max = CloudConstants.MAX_PET_GALLERY_IMAGES, message = "At most {max} picture media items.")
    private List<UUID> myPicturesMediaIds;
}
