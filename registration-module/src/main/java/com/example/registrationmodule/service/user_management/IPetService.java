package com.example.registrationmodule.service.user_management;

import com.example.registrationmodule.model.dto.pet.UpdatePetDTO;
import com.example.registrationmodule.model.entity.user_management.Pet;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface IPetService {

    Pet savePet(Pet pet);

    Optional<Pet> getPetById(UUID petId);

    List<Pet> getPetsByUserId(UUID userId);

    boolean existsById(UUID petId);

    Pet partialUpdatePet(UUID petId, UpdatePetDTO petDto);

    void deleteById(UUID petId);
}
