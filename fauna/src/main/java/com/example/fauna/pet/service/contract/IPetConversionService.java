package com.example.fauna.pet.service.contract;

import com.example.fauna.pet.model.entity.Pet;
import com.example.fauna.pet.model.dto.PetDTO;

import java.time.LocalDate;

public interface IPetConversionService {
    PetDTO mapToPetDTO(Pet pet);

    Pet mapToPet(PetDTO petDTO);

    String getPetAge(LocalDate dateOfBirth);
}
