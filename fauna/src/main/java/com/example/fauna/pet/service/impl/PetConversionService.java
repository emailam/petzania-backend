package com.example.fauna.pet.service;

import com.example.fauna.pet.model.entity.Pet;
import com.example.fauna.pet.model.dto.PetDTO;
import com.example.fauna.user.UserNotFound;
import jakarta.transaction.Transactional;
import lombok.AllArgsConstructor;
import org.springframework.stereotype.Service;

import java.time.LocalDate;
import java.time.Period;

@Service
@AllArgsConstructor
@Transactional
public class PetConversionService implements IPetConversionService {
    @Override
    public PetDTO mapToPetDto(Pet pet) {
        if (pet == null) {
            return null;
        }
        return PetDTO.builder()
                .petId(pet.getPetId())
                .name(pet.getName())
                .description(pet.getDescription())
                .gender(pet.getGender())
                .dateOfBirth(pet.getDateOfBirth())
                .age(getPetAge(pet.getDateOfBirth()))
                .breed(pet.getBreed())
                .species(pet.getSpecies())
                .myVaccinesURLs(mediaService.resolveUrls(pet.getMyVaccinesMediaIds()))
                .myPicturesURLs(mediaService.resolveUrls(pet.getMyPicturesMediaIds()))
                .userId(pet.getUserId())
                .build();
    }

    @Override
    public Pet mapToPet(PetDTO petDto) {
        Pet pet = new Pet();

        pet.setName(petDto.getName());
        pet.setDescription(petDto.getDescription());
        pet.setGender(petDto.getGender());
        pet.setDateOfBirth(petDto.getDateOfBirth());
        pet.setBreed(petDto.getBreed());
        pet.setSpecies(petDto.getSpecies());
        pet.setMyVaccinesMediaIds(petDto.getMyVaccinesMediaIds());
        pet.setMyPicturesMediaIds(petDto.getMyPicturesMediaIds());

        if (!userRepository.existsById(petDto.getUserId())) {
            throw new UserNotFound("User not found");
        }
        pet.setUserId(petDto.getUserId());

        return pet;
    }

    @Override
    public String getPetAge(LocalDate dateOfBirth) {
        Period period = Period.between(dateOfBirth, LocalDate.now());
        int years = period.getYears();
        int months = period.getMonths();

        if (years > 0) {
            return years + " years" + (months > 0 ? " " + months + " months" : "");
        } else {
            return months + " months";
        }
    }
}
