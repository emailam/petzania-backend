package com.example.fauna.pet.service.contract;

import com.example.fauna.pet.model.entity.Pet;
import com.example.fauna.pet.model.dto.PetDTO;
import com.example.fauna.pet.model.dto.UpdatePetDTO;

import java.util.List;
import java.util.UUID;

public interface IPetService {
    Pet savePet(Pet pet);

    PetDTO getPetById(UUID petId);

    List<Pet> getPetsByUserId(UUID userId);

    Pet partialUpdatePet(UUID petId, UpdatePetDTO petDTO);

    void deleteById(UUID petId);
}
