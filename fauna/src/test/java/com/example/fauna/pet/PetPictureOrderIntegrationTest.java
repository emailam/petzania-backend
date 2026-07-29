package com.example.fauna.pet;

import com.example.fauna.cloud.model.entity.Media;
import com.example.fauna.cloud.model.enums.MediaPurpose;
import com.example.fauna.cloud.repository.MediaRepository;
import com.example.fauna.pet.model.entity.Pet;
import com.example.fauna.pet.model.enums.Gender;
import com.example.fauna.pet.model.enums.PetSpecies;
import com.example.fauna.pet.repository.PetRepository;
import com.example.fauna.support.IntegrationTestBase;
import com.example.fauna.support.TestDataUtil;
import com.example.fauna.user.model.entity.User;
import com.example.fauna.user.repository.UserRepository;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;

class PetPictureOrderIntegrationTest extends IntegrationTestBase {

    @Autowired
    private PetRepository petRepository;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private MediaRepository mediaRepository;

    @PersistenceContext
    private EntityManager entityManager;

    @Test
    @Transactional
    void pictureOrder_isStableAcrossReload() {
        User owner = userRepository.save(TestDataUtil.createTestUser("pictureOrderOwner"));
        UUID first = saveGalleryMedia(owner.getUserId()).getMediaId();
        UUID second = saveGalleryMedia(owner.getUserId()).getMediaId();
        UUID third = saveGalleryMedia(owner.getUserId()).getMediaId();

        Pet pet = TestDataUtil.createTestPet(owner.getUserId(), "Orderly", PetSpecies.DOG, Gender.MALE, 12);
        pet.setMyPicturesMediaIds(new ArrayList<>(List.of(first, second, third)));
        pet = petRepository.saveAndFlush(pet);
        UUID petId = pet.getPetId();

        entityManager.clear();

        Pet reloaded = petRepository.findById(petId).orElseThrow();
        assertEquals(List.of(first, second, third), reloaded.getMyPicturesMediaIds());

        reloaded.setMyPicturesMediaIds(new ArrayList<>(List.of(second, first, third)));
        petRepository.saveAndFlush(reloaded);
        entityManager.clear();

        Pet reordered = petRepository.findById(petId).orElseThrow();
        assertEquals(second, reordered.getMyPicturesMediaIds().getFirst());
        assertEquals(List.of(second, first, third), reordered.getMyPicturesMediaIds());
    }

    private Media saveGalleryMedia(UUID userId) {
        return mediaRepository.save(Media.builder()
                .userId(userId)
                .key("pets/" + userId + "/" + UUID.randomUUID() + ".jpg")
                .type("image/jpeg")
                .format("jpg")
                .purpose(MediaPurpose.PET_GALLERY)
                .fileSizeBytes(1024)
                .uploadedAt(Instant.now())
                .build());
    }
}
