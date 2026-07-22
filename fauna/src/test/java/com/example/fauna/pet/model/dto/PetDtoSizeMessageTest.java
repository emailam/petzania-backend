package com.example.fauna.pet.model.dto;

import com.example.fauna.cloud.constant.CloudConstants;
import com.example.fauna.pet.model.enums.Gender;
import com.example.fauna.pet.model.enums.PetSpecies;
import jakarta.validation.ConstraintViolation;
import jakarta.validation.Validation;
import jakarta.validation.Validator;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.UUID;
import java.util.stream.IntStream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;

class PetDtoSizeMessageTest {

    private final Validator validator = Validation.buildDefaultValidatorFactory().getValidator();

    @Test
    void sizeMessageInterpolatesMaxFromConstant() {
        List<UUID> tooManyPictures = IntStream.range(0, CloudConstants.MAX_PET_GALLERY_IMAGES + 1)
                .mapToObj(i -> UUID.randomUUID())
                .toList();

        PetDTO pet = PetDTO.builder()
                .name("Test")
                .gender(Gender.MALE)
                .dateOfBirth(java.time.LocalDate.of(2020, 1, 1))
                .breed("LABRADOR_RETRIEVER")
                .species(PetSpecies.DOG)
                .myPicturesMediaIds(tooManyPictures)
                .build();

        var violations = validator.validate(pet);
        assertFalse(violations.isEmpty());

        String message = violations.stream()
                .filter(v -> "myPicturesMediaIds".equals(v.getPropertyPath().toString()))
                .map(ConstraintViolation::getMessage)
                .findFirst()
                .orElseThrow();

        assertEquals(
                "At most " + CloudConstants.MAX_PET_GALLERY_IMAGES + " picture media items.",
                message);
    }
}
