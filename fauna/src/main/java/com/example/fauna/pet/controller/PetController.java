package com.example.fauna.pet.controller;

import com.example.fauna._common.annotation.RateLimit;
import com.example.fauna.pet.model.entity.Pet;
import com.example.fauna.pet.model.dto.PetDTO;
import com.example.fauna.pet.model.dto.UpdatePetDTO;
import com.example.fauna.pet.model.enums.CatBreed;
import com.example.fauna.pet.model.enums.DogBreed;
import com.example.fauna.pet.service.contract.IPetConversionService;
import com.example.fauna.pet.service.contract.IPetService;
import com.example.fauna._common.model.exception.UserAccessDenied;
import com.example.fauna.user.model.exception.UserNotFound;
import com.example.fauna.user.model.misc.UserPrincipal;
import com.example.fauna.user.service.contract.IUserService;
import com.example.fauna._common.util.SecurityUtils;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.AllArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Collectors;

@AllArgsConstructor
@RestController
@RequestMapping("/api")
@Tag(name = "Pet", description = "Endpoints for pet management")
public class PetController {

    private final IUserService userService;
    private final IPetService petService;
    private final IPetConversionService petConversionService;

    @Operation(summary = "Create a new pet for the current user")
    @PostMapping("/pet")
    @RateLimit
    public ResponseEntity<PetDTO> createPet(@Valid @RequestBody PetDTO petDto){

        UserPrincipal userPrincipal = SecurityUtils.getCurrentUser();
        UUID userId = userPrincipal.getUserId();

        petDto.setUserId(userId);

        Pet pet = petConversionService.mapToPet(petDto);
        Pet createdPet = petService.savePet(pet);
        return new ResponseEntity<>(
                petConversionService.mapToPetDTO(createdPet),
                HttpStatus.CREATED
        );
    }

    @Operation(summary = "Get pet details by pet ID")
    @GetMapping("/pet/{petId}")
    @RateLimit
    public ResponseEntity<PetDTO> getPetById(@PathVariable(name = "petId") UUID petId) {
        return new ResponseEntity<>(petService.getPetById(petId), HttpStatus.OK);
    }

    @Operation(summary = "Get all valid breeds grouped by species")
    @GetMapping("/pet/breeds")
    @RateLimit
    public ResponseEntity<Map<String, List<String>>> getBreeds() {
        return ResponseEntity.ok(Map.of(
                "cat", Arrays.stream(CatBreed.values()).map(Enum::name).toList(),
                "dog", Arrays.stream(DogBreed.values()).map(Enum::name).toList()));
    }

    @Operation(summary = "Get all pets by user ID")
    @GetMapping("/user/{userId}/pets")
    @RateLimit
    public ResponseEntity<List<PetDTO>> getAllPetsByUserId(@PathVariable(name = "userId") UUID userId) {
        if (!userService.userExistsById(userId)) {
            throw new UserNotFound("User not found with ID: " + userId);
        }

        List<Pet> pets = petService.getPetsByUserId(userId);
        return new ResponseEntity<>(
                pets.stream()
                .map(petConversionService::mapToPetDTO)
                .collect(Collectors.toList()),
                HttpStatus.OK);
    }

    @Operation(summary = "Update pet partially by ID (only for current user)")
    @PatchMapping("/pet/{petId}")
    @RateLimit
    public ResponseEntity<PetDTO> updatePetById(@PathVariable("petId") UUID petId,
                                                @Valid @RequestBody UpdatePetDTO updatePetDto) {

        UserPrincipal userPrincipal = SecurityUtils.getCurrentUser();
        UUID userId = userPrincipal.getUserId();

        if (!petService.getPetById(petId).getUserId().equals(userId)) {
            throw new UserAccessDenied("You can only update your pets");
        }

        Pet updatedPet = petService.partialUpdatePet(petId, updatePetDto);

        return new ResponseEntity<>(
                petConversionService.mapToPetDTO(updatedPet),
                HttpStatus.OK
        );
    }

    @Operation(summary = "Delete pet by ID (only for current user)")
    @DeleteMapping("/pet/{petId}")
    @RateLimit
    public ResponseEntity<Void> deletePetById(@PathVariable(name = "petId") UUID petId) {
        UserPrincipal userPrincipal = SecurityUtils.getCurrentUser();
        UUID userId = userPrincipal.getUserId();

        if (!petService.getPetById(petId).getUserId().equals(userId)) {
            throw new UserAccessDenied("You can only delete your pets");
        }

        petService.deleteById(petId);
        return new ResponseEntity<>(HttpStatus.NO_CONTENT);
    }
}
