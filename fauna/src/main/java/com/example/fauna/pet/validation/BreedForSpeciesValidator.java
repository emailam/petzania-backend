package com.example.fauna.pet.validation;

import com.example.fauna.pet.model.dto.PetDTO;
import com.example.fauna.pet.model.enums.CatBreed;
import com.example.fauna.pet.model.enums.DogBreed;
import com.example.fauna.pet.model.enums.PetSpecies;
import jakarta.validation.ConstraintValidator;
import jakarta.validation.ConstraintValidatorContext;

import java.util.Arrays;

public class BreedForSpeciesValidator implements ConstraintValidator<ValidBreedForSpecies, PetDTO> {

    @Override
    public boolean isValid(PetDTO dto, ConstraintValidatorContext context) {
        if (dto == null || !isValidBreed(dto.getSpecies(), dto.getBreed())) {
            if (dto != null) {
                context.disableDefaultConstraintViolation();
                context.buildConstraintViolationWithTemplate(context.getDefaultConstraintMessageTemplate())
                        .addPropertyNode("breed")
                        .addConstraintViolation();
            }
            return dto == null;
        }
        return true;
    }

    /**
     * True when the breed is a valid enum for the given species. Presence of species/breed is
     * enforced by the field-level {@code @NotNull}/{@code @NotBlank}, so a null/blank pair passes
     * here to avoid duplicate violations.
     */
    public static boolean isValidBreed(PetSpecies species, String breed) {
        if (species == null || breed == null || breed.isBlank()) {
            return true;
        }
        String normalized = breed.trim().replaceAll("\\s+", "_");
        return switch (species) {
            case CAT -> matches(CatBreed.values(), normalized);
            case DOG -> matches(DogBreed.values(), normalized);
        };
    }

    private static boolean matches(Enum<?>[] values, String normalized) {
        return Arrays.stream(values).anyMatch(v -> v.name().equalsIgnoreCase(normalized));
    }
}
