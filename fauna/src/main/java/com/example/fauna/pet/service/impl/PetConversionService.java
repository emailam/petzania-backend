package com.example.fauna.pet.service.impl;

import com.example.fauna.cloud.service.impl.MediaService;
import com.example.fauna.pet.model.entity.Pet;
import com.example.fauna.pet.model.dto.PetDTO;
import com.example.fauna.pet.service.contract.IPetConversionService;
import com.example.fauna.user.model.exception.UserNotFound;
import com.example.fauna.user.repository.UserRepository;
import jakarta.transaction.Transactional;
import lombok.AllArgsConstructor;
import org.springframework.stereotype.Service;

import java.time.LocalDate;
import java.time.Period;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@Service
@AllArgsConstructor
@Transactional
public class PetConversionService implements IPetConversionService {
    private final UserRepository userRepository;
    private final MediaService mediaService;

    @Override
    public PetDTO mapToPetDTO(Pet pet) {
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
                .myVaccinesMediaIds(copyIds(pet.getMyVaccinesMediaIds()))
                .myPicturesMediaIds(copyIds(pet.getMyPicturesMediaIds()))
                .myVaccinesURLs(urlsInOrder(pet.getMyVaccinesMediaIds()))
                .myPicturesURLs(urlsInOrder(pet.getMyPicturesMediaIds()))
                .userId(pet.getUserId())
                .createdAt(pet.getCreatedAt())
                .updatedAt(pet.getUpdatedAt())
                .build();
    }

    private List<String> urlsInOrder(List<UUID> mediaIds) {
        if (mediaIds == null || mediaIds.isEmpty()) {
            return List.of();
        }
        Map<UUID, String> urls = mediaService.resolveUrlMap(mediaIds);
        return mediaIds.stream()
                .map(id -> id == null ? null : urls.get(id))
                .toList();
    }

    private List<UUID> copyIds(List<UUID> mediaIds) {
        return mediaIds == null ? List.of() : List.copyOf(mediaIds);
    }

    @Override
    public Pet mapToPet(PetDTO petDTO) {
        Pet pet = new Pet();

        pet.setName(petDTO.getName());
        pet.setDescription(petDTO.getDescription());
        pet.setGender(petDTO.getGender());
        pet.setDateOfBirth(petDTO.getDateOfBirth());
        pet.setBreed(petDTO.getBreed());
        pet.setSpecies(petDTO.getSpecies());
        pet.setMyVaccinesMediaIds(petDTO.getMyVaccinesMediaIds());
        pet.setMyPicturesMediaIds(petDTO.getMyPicturesMediaIds());

        if (!userRepository.existsById(petDTO.getUserId())) {
            throw new UserNotFound("User not found");
        }
        pet.setUserId(petDTO.getUserId());

        return pet;
    }

    @Override
    public String getPetAge(LocalDate dateOfBirth) {
        Period period = Period.between(dateOfBirth, LocalDate.now());
        int years = period.getYears();
        int months = period.getMonths();
        int days = Math.max(1, period.getDays());

        if (years > 0) {
            String age = years + (years == 1 ? " year" : " years");
            return months > 0
                    ? age + " " + months + (months == 1 ? " month" : " months")
                    : age;
        } else if (months > 0) {
            return months + (months == 1 ? " month" : " months");
        }
        return days + (days == 1 ? " day" : " days");
    }
}
