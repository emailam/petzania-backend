package com.example.fauna.pet;

import com.example.fauna.activity.model.entity.Activity;
import com.example.fauna.activity.model.entity.ActivityReaction;
import com.example.fauna.activity.model.enums.ActivityReactionType;
import com.example.fauna.activity.model.enums.ActivityType;
import com.example.fauna.activity.repository.ActivityReactionRepository;
import com.example.fauna.activity.repository.ActivityRepository;
import com.example.fauna.notification.model.entity.Notification;
import com.example.fauna.notification.model.enums.NotificationStatus;
import com.example.fauna.notification.model.enums.NotificationType;
import com.example.fauna.notification.repository.NotificationRepository;
import com.example.fauna.pet.model.entity.Pet;
import com.example.fauna.pet.model.enums.Gender;
import com.example.fauna.pet.model.enums.PetSpecies;
import com.example.fauna.pet.repository.PetRepository;
import com.example.fauna.pet.service.contract.IPetService;
import com.example.fauna.support.IntegrationTestBase;
import com.example.fauna.support.TestDataUtil;
import com.example.fauna.user.model.entity.User;
import com.example.fauna.user.service.contract.IUserService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

public class PetDeletionIntegrationTest extends IntegrationTestBase {

    @Autowired private IUserService userService;
    @Autowired private IPetService petService;
    @Autowired private PetRepository petRepository;
    @Autowired private ActivityRepository activityRepository;
    @Autowired private ActivityReactionRepository activityReactionRepository;
    @Autowired private NotificationRepository notificationRepository;

    @Test
    void deletePet_softDeletesReferencesAndKeepsUnrelatedRecords() throws Exception {
        User owner = userService.saveUser(TestDataUtil.createTestUser("deleteOwner"));
        User otherUser = userService.saveUser(TestDataUtil.createTestUser("deleteOther"));
        String ownerToken = obtainAccessToken(owner.getEmail(), DEFAULT_PASSWORD);

        Pet deletedPet = petService.savePet(TestDataUtil.createTestPet(
                owner.getUserId(), "DeletedPet", PetSpecies.DOG, Gender.MALE, 24));
        Pet unrelatedPet = petService.savePet(TestDataUtil.createTestPet(
                otherUser.getUserId(), "UnrelatedPet", PetSpecies.DOG, Gender.FEMALE, 24));

        Activity relatedActivity = activityRepository.save(Activity.builder()
                .authorId(owner.getUserId())
                .type(ActivityType.NEW_PET)
                .subjectPetId(deletedPet.getPetId())
                .build());
        Activity unrelatedActivity = activityRepository.save(Activity.builder()
                .authorId(otherUser.getUserId())
                .type(ActivityType.NEW_PET)
                .subjectPetId(unrelatedPet.getPetId())
                .build());

        ActivityReaction relatedReaction = activityReactionRepository.save(ActivityReaction.builder()
                .activityId(relatedActivity.getId())
                .userId(otherUser.getUserId())
                .reactionType(ActivityReactionType.LIKE)
                .build());
        ActivityReaction unrelatedReaction = activityReactionRepository.save(ActivityReaction.builder()
                .activityId(unrelatedActivity.getId())
                .userId(owner.getUserId())
                .reactionType(ActivityReactionType.LIKE)
                .build());

        Notification relatedNotification = notificationRepository.save(Notification.builder()
                .initiatorId(owner.getUserId())
                .recipientId(otherUser.getUserId())
                .payload(Map.of("petId", deletedPet.getPetId().toString()))
                .message("Related notification")
                .type(NotificationType.PET_PARTNER_REQUEST)
                .status(NotificationStatus.UNREAD)
                .build());
        Notification unrelatedNotification = notificationRepository.save(Notification.builder()
                .initiatorId(otherUser.getUserId())
                .recipientId(owner.getUserId())
                .payload(Map.of("petId", unrelatedPet.getPetId().toString()))
                .message("Unrelated notification")
                .type(NotificationType.PET_PARTNER_REQUEST)
                .status(NotificationStatus.UNREAD)
                .build());

        mockMvc.perform(get("/api/pet/{petId}", deletedPet.getPetId())
                        .header("Authorization", ownerToken))
                .andExpect(status().isOk());

        mockMvc.perform(delete("/api/pet/{petId}", deletedPet.getPetId())
                        .header("Authorization", ownerToken))
                .andExpect(status().isNoContent());

        assertFalse(petRepository.existsById(deletedPet.getPetId()));
        assertFalse(activityRepository.existsById(relatedActivity.getId()));
        assertFalse(activityReactionRepository.existsById(relatedReaction.getId()));
        assertFalse(notificationRepository.existsById(relatedNotification.getNotificationId()));

        assertTrue(petRepository.existsById(unrelatedPet.getPetId()));
        assertTrue(activityRepository.existsById(unrelatedActivity.getId()));
        assertTrue(activityReactionRepository.existsById(unrelatedReaction.getId()));
        assertTrue(notificationRepository.existsById(unrelatedNotification.getNotificationId()));

        assertEquals(1L, jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM pets WHERE pet_id = ? AND deleted_at IS NOT NULL",
                Long.class,
                deletedPet.getPetId()));
        assertEquals(1L, jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM activities WHERE id = ? AND deleted_at IS NOT NULL",
                Long.class,
                relatedActivity.getId()));
        assertEquals(1L, jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM activity_reactions WHERE id = ? AND deleted_at IS NOT NULL",
                Long.class,
                relatedReaction.getId()));
        assertEquals(1L, jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM notifications WHERE notification_id = ? AND deleted_at IS NOT NULL",
                Long.class,
                relatedNotification.getNotificationId()));

        mockMvc.perform(get("/api/pet/{petId}", deletedPet.getPetId())
                        .header("Authorization", ownerToken))
                .andExpect(status().isNotFound());
    }
}
