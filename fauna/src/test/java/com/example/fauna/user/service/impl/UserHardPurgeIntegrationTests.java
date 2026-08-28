package com.example.fauna.user.service.impl;

import com.amazonaws.services.s3.AmazonS3;
import com.example.fauna.activity.model.entity.Activity;
import com.example.fauna.activity.model.entity.ActivityReaction;
import com.example.fauna.activity.model.enums.ActivityReactionType;
import com.example.fauna.activity.model.enums.ActivityType;
import com.example.fauna.activity.repository.ActivityReactionRepository;
import com.example.fauna.activity.repository.ActivityRepository;
import com.example.fauna.chat.model.entity.Chat;
import com.example.fauna.chat.model.entity.Message;
import com.example.fauna.chat.repository.ChatRepository;
import com.example.fauna.chat.repository.MessageRepository;
import com.example.fauna.cloud.model.entity.Media;
import com.example.fauna.cloud.model.enums.MediaPurpose;
import com.example.fauna.cloud.repository.MediaRepository;
import com.example.fauna.notification.model.NotificationPayloadKeys;
import com.example.fauna.notification.model.entity.Notification;
import com.example.fauna.notification.model.enums.NotificationStatus;
import com.example.fauna.notification.model.enums.NotificationType;
import com.example.fauna.notification.repository.NotificationRepository;
import com.example.fauna.partner.model.entity.PetMatch;
import com.example.fauna.partner.model.entity.PetPartnerRequest;
import com.example.fauna.partner.model.enums.PartnerRequestStatus;
import com.example.fauna.partner.repository.PetMatchRepository;
import com.example.fauna.partner.repository.PetPartnerRequestRepository;
import com.example.fauna.pet.model.entity.Pet;
import com.example.fauna.pet.model.enums.Gender;
import com.example.fauna.pet.model.enums.PetSpecies;
import com.example.fauna.pet.repository.PetRepository;
import com.example.fauna.social.model.entity.Block;
import com.example.fauna.social.model.entity.Follow;
import com.example.fauna.social.repository.BlockRepository;
import com.example.fauna.social.repository.FollowRepository;
import com.example.fauna.support.IntegrationTestBase;
import com.example.fauna.support.TestDataUtil;
import com.example.fauna.user.model.entity.User;
import com.example.fauna.user.repository.UserHardPurgeRepository;
import com.example.fauna.user.repository.UserRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;

import java.sql.Timestamp;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.locks.LockSupport;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.clearInvocations;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;

class UserHardPurgeIntegrationTests extends IntegrationTestBase {

    @Autowired private UserRepository userRepository;
    @Autowired private PetRepository petRepository;
    @Autowired private MediaRepository mediaRepository;
    @Autowired private ChatRepository chatRepository;
    @Autowired private MessageRepository messageRepository;
    @Autowired private FollowRepository followRepository;
    @Autowired private BlockRepository blockRepository;
    @Autowired private NotificationRepository notificationRepository;
    @Autowired private ActivityRepository activityRepository;
    @Autowired private ActivityReactionRepository activityReactionRepository;
    @Autowired private PetPartnerRequestRepository partnerRequestRepository;
    @Autowired private PetMatchRepository petMatchRepository;
    @Autowired private UserDeletionOrchestrator deletionOrchestrator;
    @Autowired private UserHardPurgeService hardPurgeService;
    @Autowired private AmazonS3 amazonS3;
    @MockitoSpyBean private UserHardPurgeRepository hardPurgeRepository;

    @Test
    void migrationReplacesDeleteCascadesAndForeignKeysBlockIncompleteDeletion() {
        Set<String> expectedForeignKeys = Set.of(
                "activities.author_id->users.user_id:NO ACTION",
                "activities.partner_owner_id->users.user_id:NO ACTION",
                "activity_reactions.activity_id->activities.id:NO ACTION",
                "activity_reactions.user_id->users.user_id:NO ACTION",
                "blocks.blocked_id->users.user_id:NO ACTION",
                "blocks.blocker_id->users.user_id:NO ACTION",
                "chats.user1_id->users.user_id:NO ACTION",
                "chats.user2_id->users.user_id:NO ACTION",
                "follows.followed_id->users.user_id:NO ACTION",
                "follows.follower_id->users.user_id:NO ACTION",
                "media.user_id->users.user_id:SET NULL",
                "messages.chat_id->chats.chat_id:NO ACTION",
                "messages.media_id->media.media_id:SET NULL",
                "messages.sender_id->users.user_id:NO ACTION",
                "notifications.recipient_id->users.user_id:NO ACTION",
                "pet_matches.pet_a_id->pets.pet_id:NO ACTION",
                "pet_matches.pet_b_id->pets.pet_id:NO ACTION",
                "pet_partner_requests.from_pet_id->pets.pet_id:NO ACTION",
                "pet_partner_requests.to_pet_id->pets.pet_id:NO ACTION",
                "pets.user_id->users.user_id:NO ACTION",
                "pets_pictures_media_ids.pet_id->pets.pet_id:NO ACTION",
                "pets_pictures_media_ids.picture_media_id->media.media_id:NO ACTION",
                "pets_vaccines_media_ids.pet_id->pets.pet_id:NO ACTION",
                "pets_vaccines_media_ids.vaccine_media_id->media.media_id:NO ACTION",
                "users.profile_picture_media_id->media.media_id:SET NULL");

        List<String> actualForeignKeyRows = jdbcTemplate.queryForList(
                """
                SELECT tc.table_name || '.' || kcu.column_name || '->'
                       || ccu.table_name || '.' || ccu.column_name || ':' || rc.delete_rule
                FROM information_schema.table_constraints tc
                JOIN information_schema.key_column_usage kcu
                  ON kcu.constraint_schema = tc.constraint_schema
                 AND kcu.constraint_name = tc.constraint_name
                JOIN information_schema.referential_constraints rc
                  ON rc.constraint_schema = tc.constraint_schema
                 AND rc.constraint_name = tc.constraint_name
                JOIN information_schema.constraint_column_usage ccu
                  ON ccu.constraint_schema = rc.unique_constraint_schema
                 AND ccu.constraint_name = rc.unique_constraint_name
                WHERE tc.constraint_type = 'FOREIGN KEY'
                  AND tc.table_schema = 'public'
                """,
                String.class);
        assertEquals(expectedForeignKeys.size(), actualForeignKeyRows.size());
        assertEquals(expectedForeignKeys, new HashSet<>(actualForeignKeyRows));

        User user = createUser("constraintOwner");
        Pet pet = petRepository.save(TestDataUtil.createTestPet(
                user.getUserId(), "Constraint pet", PetSpecies.DOG, Gender.MALE, 12));

        assertThrows(DataIntegrityViolationException.class,
                () -> jdbcTemplate.update("DELETE FROM users WHERE user_id = ?", user.getUserId()));
        assertEquals(1, rawCount("users", "user_id", user.getUserId()));
        assertEquals(1, rawCount("pets", "pet_id", pet.getPetId()));
    }

    @Test
    void purgeOneOnlyDeletesAccountsPastTheRetentionPeriod() {
        Instant now = Instant.now();
        Instant cutoff = now.minusSeconds(30L * 24 * 60 * 60);
        User old = createUser("oldDeleted");
        User recent = createUser("recentDeleted");
        markDeletedAt(old.getUserId(), now.minusSeconds(31L * 24 * 60 * 60));
        markDeletedAt(recent.getUserId(), now.minusSeconds(29L * 24 * 60 * 60));

        assertTrue(hardPurgeService.purgeOne(old.getUserId(), cutoff));
        assertFalse(hardPurgeService.purgeOne(recent.getUserId(), cutoff));
        assertEquals(0, rawCount("users", "user_id", old.getUserId()));
        assertEquals(1, rawCount("users", "user_id", recent.getUserId()));
    }

    @Test
    void purgeOneManuallyDeletesTheCompleteUserGraphAndPreservesSurvivors() {
        clearInvocations(amazonS3);
        User deleted = createUser("hardDeleted");
        User survivor = createUser("hardSurvivor");
        User reactor = createUser("hardReactor");
        User unrelated = createUser("hardUnrelated");

        Media deletedPicture = createMedia(deleted, "deleted-picture.jpg", MediaPurpose.PET_GALLERY);
        Media deletedVaccine = createMedia(deleted, "deleted-vaccine.pdf", MediaPurpose.VACCINE_RECORD);
        Media deletedProfile = createMedia(deleted, "deleted-profile.jpg", MediaPurpose.PROFILE_PICTURE);
        Media survivorMedia = createMedia(survivor, "survivor-picture.jpg", MediaPurpose.PET_GALLERY);
        jdbcTemplate.update("UPDATE users SET profile_picture_media_id = ? WHERE user_id = ?",
                deletedProfile.getMediaId(), deleted.getUserId());

        Pet deletedPet = TestDataUtil.createTestPet(
                deleted.getUserId(), "Deleted pet", PetSpecies.DOG, Gender.MALE, 24);
        deletedPet.setMyPicturesMediaIds(List.of(deletedPicture.getMediaId()));
        deletedPet.setMyVaccinesMediaIds(List.of(deletedVaccine.getMediaId()));
        deletedPet = petRepository.save(deletedPet);
        Pet survivorPet = TestDataUtil.createTestPet(
                survivor.getUserId(), "Survivor pet", PetSpecies.DOG, Gender.FEMALE, 24);
        survivorPet.setMyPicturesMediaIds(List.of(survivorMedia.getMediaId()));
        survivorPet = petRepository.save(survivorPet);
        Pet unrelatedPet = petRepository.save(TestDataUtil.createTestPet(
                unrelated.getUserId(), "Unrelated pet", PetSpecies.CAT, Gender.FEMALE, 18));

        assertEquals(1, rawCount("pets_pictures_media_ids", "pet_id", deletedPet.getPetId()));
        assertEquals(1, rawCount("pets_vaccines_media_ids", "pet_id", deletedPet.getPetId()));
        assertEquals(1, rawCount("pets_pictures_media_ids", "pet_id", survivorPet.getPetId()));

        PetPartnerRequest request = partnerRequestRepository.save(PetPartnerRequest.builder()
                .fromPetId(deletedPet.getPetId())
                .toPetId(survivorPet.getPetId())
                .fromOwnerId(deleted.getUserId())
                .toOwnerId(survivor.getUserId())
                .status(PartnerRequestStatus.PENDING)
                .build());
        PetMatch match = petMatchRepository.save(PetMatch.builder()
                .petAId(deletedPet.getPetId())
                .petBId(survivorPet.getPetId())
                .build());

        Chat deletedChat = chatRepository.save(TestDataUtil.chat(deleted.getUserId(), survivor.getUserId()));
        Message deletedMessage = TestDataUtil.message(
                deletedChat.getChatId(), deleted.getUserId(), "deleted conversation");
        deletedMessage.setMediaId(deletedPicture.getMediaId());
        deletedMessage = messageRepository.save(deletedMessage);
        Chat unrelatedChat = chatRepository.save(TestDataUtil.chat(survivor.getUserId(), unrelated.getUserId()));
        Message unrelatedMessage = messageRepository.save(TestDataUtil.message(
                unrelatedChat.getChatId(), survivor.getUserId(), "surviving conversation"));

        Follow follow = followRepository.save(TestDataUtil.follow(deleted.getUserId(), survivor.getUserId()));
        Block block = blockRepository.save(TestDataUtil.block(reactor.getUserId(), deleted.getUserId()));

        Activity authoredActivity = activityRepository.save(Activity.builder()
                .authorId(deleted.getUserId())
                .type(ActivityType.NEW_PET)
                .subjectPetId(deletedPet.getPetId())
                .build());
        Activity partnerActivity = activityRepository.save(Activity.builder()
                .authorId(survivor.getUserId())
                .type(ActivityType.MATCHED)
                .matchId(match.getId())
                .subjectPetId(survivorPet.getPetId())
                .partnerPetId(deletedPet.getPetId())
                .partnerOwnerId(deleted.getUserId())
                .build());
        Activity unrelatedActivity = activityRepository.save(Activity.builder()
                .authorId(unrelated.getUserId())
                .type(ActivityType.NEW_PET)
                .subjectPetId(unrelatedPet.getPetId())
                .build());
        ActivityReaction authoredReaction = createReaction(authoredActivity, reactor);
        ActivityReaction partnerReaction = createReaction(partnerActivity, reactor);
        ActivityReaction unrelatedReaction = createReaction(unrelatedActivity, reactor);

        Notification receivedNotification = createNotification(
                survivor.getUserId(), deleted.getUserId(), "received by deleted", Map.of());
        Notification initiatedNotification = createNotification(
                deleted.getUserId(), survivor.getUserId(), "initiated by deleted", Map.of());
        Notification activityNotification = createNotification(
                reactor.getUserId(), survivor.getUserId(), "references deleted activity",
                Map.of(NotificationPayloadKeys.ACTIVITY_ID, partnerActivity.getId().toString()));
        Notification unrelatedNotification = createNotification(
                reactor.getUserId(), unrelated.getUserId(), "unrelated", Map.of());

        userRepository.deleteById(deleted.getUserId());
        deletionOrchestrator.softDeleteUserData(deleted.getUserId());
        Instant cutoff = Instant.now().minusSeconds(30L * 24 * 60 * 60);
        markDeletedAt(deleted.getUserId(), cutoff.minusSeconds(24 * 60 * 60));

        assertTrue(hardPurgeService.purgeOne(deleted.getUserId(), cutoff));
        assertFalse(hardPurgeService.purgeOne(deleted.getUserId(), cutoff));

        assertGone("users", "user_id", deleted.getUserId());
        assertGone("pets", "pet_id", deletedPet.getPetId());
        assertGone("pets_pictures_media_ids", "pet_id", deletedPet.getPetId());
        assertGone("pets_pictures_media_ids", "picture_media_id", deletedPicture.getMediaId());
        assertGone("pets_vaccines_media_ids", "pet_id", deletedPet.getPetId());
        assertGone("pets_vaccines_media_ids", "vaccine_media_id", deletedVaccine.getMediaId());
        assertGone("media", "media_id", deletedPicture.getMediaId());
        assertGone("media", "media_id", deletedVaccine.getMediaId());
        assertGone("media", "media_id", deletedProfile.getMediaId());
        assertGone("pet_partner_requests", "id", request.getId());
        assertGone("pet_matches", "id", match.getId());
        assertGone("chats", "chat_id", deletedChat.getChatId());
        assertGone("messages", "message_id", deletedMessage.getMessageId());
        assertGone("follows", "id", follow.getId());
        assertGone("blocks", "block_id", block.getBlockId());
        assertGone("activities", "id", authoredActivity.getId());
        assertGone("activities", "id", partnerActivity.getId());
        assertGone("activity_reactions", "id", authoredReaction.getId());
        assertGone("activity_reactions", "id", partnerReaction.getId());
        assertGone("notifications", "notification_id", receivedNotification.getNotificationId());
        assertGone("notifications", "notification_id", initiatedNotification.getNotificationId());
        assertGone("notifications", "notification_id", activityNotification.getNotificationId());

        assertEquals(1, rawCount("users", "user_id", survivor.getUserId()));
        assertEquals(1, rawCount("users", "user_id", reactor.getUserId()));
        assertEquals(1, rawCount("users", "user_id", unrelated.getUserId()));
        assertEquals(1, rawCount("pets", "pet_id", survivorPet.getPetId()));
        assertEquals(1, rawCount("pets_pictures_media_ids", "pet_id", survivorPet.getPetId()));
        assertEquals(1, rawCount("pets", "pet_id", unrelatedPet.getPetId()));
        assertEquals(1, rawCount("media", "media_id", survivorMedia.getMediaId()));
        assertEquals(1, rawCount("chats", "chat_id", unrelatedChat.getChatId()));
        assertEquals(1, rawCount("messages", "message_id", unrelatedMessage.getMessageId()));
        assertEquals(1, rawCount("activities", "id", unrelatedActivity.getId()));
        assertEquals(1, rawCount("activity_reactions", "id", unrelatedReaction.getId()));
        assertEquals(1, rawCount("notifications", "notification_id", unrelatedNotification.getNotificationId()));
        verifyNoInteractions(amazonS3);
    }

    @Test
    void purgeOneCoversOppositeRelationshipSidesAndIndependentDeletionPredicates() {
        User deleted = createUser("branchDeleted");
        User survivorOne = createUser("branchSurvivorOne");
        User survivorTwo = createUser("branchSurvivorTwo");
        User reactor = createUser("branchReactor");

        Pet deletedPet = petRepository.save(TestDataUtil.createTestPet(
                deleted.getUserId(), "Branch deleted pet", PetSpecies.DOG, Gender.MALE, 24));
        Pet survivorOnePet = petRepository.save(TestDataUtil.createTestPet(
                survivorOne.getUserId(), "Branch survivor one pet", PetSpecies.DOG, Gender.FEMALE, 24));
        Pet survivorTwoPet = petRepository.save(TestDataUtil.createTestPet(
                survivorTwo.getUserId(), "Branch survivor two pet", PetSpecies.CAT, Gender.FEMALE, 18));

        PetPartnerRequest incomingRequest = partnerRequestRepository.save(PetPartnerRequest.builder()
                .fromPetId(survivorOnePet.getPetId())
                .toPetId(deletedPet.getPetId())
                .fromOwnerId(survivorOne.getUserId())
                .toOwnerId(deleted.getUserId())
                .status(PartnerRequestStatus.REJECTED)
                .build());
        PetMatch matchWithDeletedPetOnSideB = petMatchRepository.save(PetMatch.builder()
                .petAId(survivorTwoPet.getPetId())
                .petBId(deletedPet.getPetId())
                .build());

        Chat memberChat = chatRepository.save(TestDataUtil.chat(
                survivorOne.getUserId(), deleted.getUserId()));
        Message survivorAuthoredMemberMessage = messageRepository.save(TestDataUtil.message(
                memberChat.getChatId(), survivorOne.getUserId(), "remove with member chat"));

        Chat survivingChat = chatRepository.save(TestDataUtil.chat(
                survivorOne.getUserId(), survivorTwo.getUserId()));
        // Isolate sender_id cleanup from chat membership; the database constrains the sender
        // to an existing user but does not require that user to be one of the participants.
        Message deletedSenderOnlyMessage = messageRepository.save(TestDataUtil.message(
                survivingChat.getChatId(), deleted.getUserId(), "remove by sender"));
        Message survivingMessage = messageRepository.save(TestDataUtil.message(
                survivingChat.getChatId(), survivorOne.getUserId(), "keep this message"));

        Follow deletedAsFollowed = followRepository.save(TestDataUtil.follow(
                survivorOne.getUserId(), deleted.getUserId()));
        Block deletedAsBlocker = blockRepository.save(TestDataUtil.block(
                deleted.getUserId(), survivorTwo.getUserId()));

        Activity authoredActivity = activityRepository.save(Activity.builder()
                .authorId(deleted.getUserId())
                .type(ActivityType.NEW_PET)
                .subjectPetId(deletedPet.getPetId())
                .build());
        Activity partnerOwnerActivity = activityRepository.save(Activity.builder()
                .authorId(survivorOne.getUserId())
                .type(ActivityType.MATCHED)
                .matchId(matchWithDeletedPetOnSideB.getId())
                .subjectPetId(survivorOnePet.getPetId())
                .partnerPetId(deletedPet.getPetId())
                .partnerOwnerId(deleted.getUserId())
                .build());
        Activity survivingActivity = activityRepository.save(Activity.builder()
                .authorId(survivorTwo.getUserId())
                .type(ActivityType.NEW_PET)
                .subjectPetId(survivorTwoPet.getPetId())
                .build());

        ActivityReaction authoredActivityReaction = createReaction(authoredActivity, reactor);
        ActivityReaction partnerActivityReaction = createReaction(partnerOwnerActivity, reactor);
        ActivityReaction deletedUsersReaction = createReaction(survivingActivity, deleted);
        ActivityReaction survivingReaction = createReaction(survivingActivity, reactor);

        Notification petNotification = createNotification(
                survivorOne.getUserId(), survivorTwo.getUserId(), "references deleted pet",
                Map.of(NotificationPayloadKeys.PET_ID, deletedPet.getPetId().toString()));
        Notification authoredActivityNotification = createNotification(
                survivorOne.getUserId(), survivorTwo.getUserId(), "references authored activity",
                Map.of(NotificationPayloadKeys.ACTIVITY_ID, authoredActivity.getId().toString()));
        Notification partnerActivityNotification = createNotification(
                survivorOne.getUserId(), survivorTwo.getUserId(), "references partner activity",
                Map.of(NotificationPayloadKeys.ACTIVITY_ID, partnerOwnerActivity.getId().toString()));
        Notification survivingNotification = createNotification(
                survivorOne.getUserId(), survivorTwo.getUserId(), "unrelated notification", Map.of());

        Instant cutoff = Instant.now().minus(Duration.ofDays(30));
        markDeletedAt(deleted.getUserId(), cutoff.minus(Duration.ofDays(1)));

        assertTrue(hardPurgeService.purgeOne(deleted.getUserId(), cutoff));

        assertGone("users", "user_id", deleted.getUserId());
        assertGone("pets", "pet_id", deletedPet.getPetId());
        assertGone("pet_partner_requests", "id", incomingRequest.getId());
        assertGone("pet_matches", "id", matchWithDeletedPetOnSideB.getId());
        assertGone("chats", "chat_id", memberChat.getChatId());
        assertGone("messages", "message_id", survivorAuthoredMemberMessage.getMessageId());
        assertGone("messages", "message_id", deletedSenderOnlyMessage.getMessageId());
        assertGone("follows", "id", deletedAsFollowed.getId());
        assertGone("blocks", "block_id", deletedAsBlocker.getBlockId());
        assertGone("activities", "id", authoredActivity.getId());
        assertGone("activities", "id", partnerOwnerActivity.getId());
        assertGone("activity_reactions", "id", authoredActivityReaction.getId());
        assertGone("activity_reactions", "id", partnerActivityReaction.getId());
        assertGone("activity_reactions", "id", deletedUsersReaction.getId());
        assertGone("notifications", "notification_id", petNotification.getNotificationId());
        assertGone("notifications", "notification_id", authoredActivityNotification.getNotificationId());
        assertGone("notifications", "notification_id", partnerActivityNotification.getNotificationId());

        assertEquals(1, rawCount("chats", "chat_id", survivingChat.getChatId()));
        assertEquals(1, rawCount("messages", "message_id", survivingMessage.getMessageId()));
        assertEquals(1, rawCount("activities", "id", survivingActivity.getId()));
        assertEquals(1, rawCount("activity_reactions", "id", survivingReaction.getId()));
        assertEquals(1, rawCount("notifications", "notification_id", survivingNotification.getNotificationId()));
        assertEquals(1, rawCount("users", "user_id", survivorOne.getUserId()));
        assertEquals(1, rawCount("users", "user_id", survivorTwo.getUserId()));
        assertEquals(1, rawCount("users", "user_id", reactor.getUserId()));
    }

    @Test
    void findEligibleUserIdsUsesStableKeysetPagesWithoutDuplicatesOrSkippedUsers() {
        Instant cutoff = Instant.now().minus(Duration.ofDays(30));
        List<UUID> eligibleIds = new ArrayList<>();
        for (int index = 0; index < 5; index++) {
            User eligible = createUser("pageEligible" + index);
            eligibleIds.add(eligible.getUserId());
            markDeletedAt(eligible.getUserId(), cutoff.minus(Duration.ofDays(1)));
        }
        User recent = createUser("pageRecent");
        markDeletedAt(recent.getUserId(), cutoff.plus(Duration.ofDays(1)));

        List<UUID> expectedOrder = hardPurgeService.findEligibleUserIds(cutoff, null, 100);
        assertEquals(5, expectedOrder.size());

        List<UUID> pagedIds = new ArrayList<>();
        UUID cursor = null;
        boolean exhausted = false;
        for (int pageNumber = 0; pageNumber < 4; pageNumber++) {
            List<UUID> page = hardPurgeService.findEligibleUserIds(cutoff, cursor, 2);
            if (page.isEmpty()) {
                exhausted = true;
                break;
            }
            assertTrue(page.size() <= 2);
            pagedIds.addAll(page);
            cursor = page.getLast();
        }

        assertTrue(exhausted, "Keyset pagination should terminate after the expected pages");
        assertEquals(expectedOrder, pagedIds);
        assertEquals(eligibleIds.size(), new HashSet<>(pagedIds).size());
        assertEquals(new HashSet<>(eligibleIds), new HashSet<>(pagedIds));
        assertFalse(pagedIds.contains(recent.getUserId()));
    }

    @Test
    void scheduledPurgeRollsBackFailedUserAndContinuesWithTheNextUser() {
        Instant expired = Instant.now().minus(Duration.ofDays(31));
        User firstCandidate = createUser("scheduleCandidateOne");
        User secondCandidate = createUser("scheduleCandidateTwo");
        User survivor = createUser("scheduleSurvivor");
        markDeletedAt(firstCandidate.getUserId(), expired);
        markDeletedAt(secondCandidate.getUserId(), expired);

        Instant cutoff = Instant.now().minus(Duration.ofDays(30));
        List<UUID> orderedCandidates = hardPurgeService.findEligibleUserIds(cutoff, null, 100);
        assertEquals(2, orderedCandidates.size());
        UUID failedUserId = orderedCandidates.getFirst();
        UUID successfulUserId = orderedCandidates.getLast();

        Pet rollbackPet = petRepository.save(TestDataUtil.createTestPet(
                failedUserId, "Rollback pet", PetSpecies.DOG, Gender.MALE, 24));
        Notification rollbackNotification = createNotification(
                survivor.getUserId(), failedUserId, "must roll back", Map.of());

        try {
            // Simulate a future dependent table that the manual cleanup accidentally misses.
            jdbcTemplate.execute(
                    """
                    CREATE TABLE hard_purge_test_blockers (
                        user_id UUID PRIMARY KEY REFERENCES users(user_id) ON DELETE NO ACTION
                    )
                    """);
            jdbcTemplate.update(
                    "INSERT INTO hard_purge_test_blockers (user_id) VALUES (?)",
                    failedUserId);
            deletionOrchestrator.hardDeleteExpiredUsers();

            assertEquals(1, rawCount("users", "user_id", failedUserId));
            assertEquals(1, rawCount("pets", "pet_id", rollbackPet.getPetId()));
            assertEquals(1, rawCount(
                    "notifications", "notification_id", rollbackNotification.getNotificationId()));
            assertGone("users", "user_id", successfulUserId);
        } finally {
            jdbcTemplate.execute("DROP TABLE IF EXISTS hard_purge_test_blockers");
        }
    }

    @Test
    void scheduledPurgeProcessesTheCandidateAfterAFullBatchOfOneHundred() {
        for (int index = 0; index < 101; index++) {
            createUser("fullBatch" + index);
        }
        jdbcTemplate.update(
                "UPDATE users SET deleted_at = ?",
                Timestamp.from(Instant.now().minus(Duration.ofDays(31))));
        assertEquals(101, tableRowCount("users"));

        deletionOrchestrator.hardDeleteExpiredUsers();

        assertEquals(0, tableRowCount("users"));
    }

    @Test
    void concurrentPurgeAttemptsLockTheUserAndOnlyOneDeletesIt() throws Exception {
        User user = createUser("concurrentPurge");
        Pet pet = petRepository.save(TestDataUtil.createTestPet(
                user.getUserId(), "Concurrent purge pet", PetSpecies.CAT, Gender.FEMALE, 18));
        Instant cutoff = Instant.now().minus(Duration.ofDays(30));
        markDeletedAt(user.getUserId(), cutoff.minus(Duration.ofDays(1)));

        CountDownLatch firstPurgeReachedDeletion = new CountDownLatch(1);
        CountDownLatch releaseFirstPurge = new CountDownLatch(1);
        AtomicBoolean pauseFirstCall = new AtomicBoolean(true);
        AtomicInteger lockingBackendPid = new AtomicInteger();

        doAnswer(invocation -> {
            if (pauseFirstCall.compareAndSet(true, false)) {
                // deleteRelatedData is reached only after lockIfEligible has acquired FOR UPDATE.
                lockingBackendPid.set(jdbcTemplate.queryForObject(
                        "SELECT pg_backend_pid()", Integer.class));
                firstPurgeReachedDeletion.countDown();
                if (!releaseFirstPurge.await(10, TimeUnit.SECONDS)) {
                    throw new AssertionError("Timed out while holding the user purge lock");
                }
            }
            return invocation.callRealMethod();
        }).when(hardPurgeRepository).deleteRelatedData(user.getUserId());

        ExecutorService executor = Executors.newFixedThreadPool(2);
        Future<Boolean> firstResult = null;
        Future<Boolean> secondResult = null;
        try {
            firstResult = executor.submit(
                    () -> hardPurgeService.purgeOne(user.getUserId(), cutoff));
            assertTrue(firstPurgeReachedDeletion.await(10, TimeUnit.SECONDS));

            secondResult = executor.submit(
                    () -> hardPurgeService.purgeOne(user.getUserId(), cutoff));
            assertTrue(waitUntilBlockedBy(lockingBackendPid.get(), Duration.ofSeconds(10)));

            releaseFirstPurge.countDown();
            List<Boolean> results = List.of(
                    firstResult.get(10, TimeUnit.SECONDS),
                    secondResult.get(10, TimeUnit.SECONDS));

            assertEquals(1L, results.stream().filter(Boolean::booleanValue).count());
            assertEquals(1L, results.stream().filter(result -> !result).count());
            assertGone("users", "user_id", user.getUserId());
            assertGone("pets", "pet_id", pet.getPetId());
            verify(hardPurgeRepository, times(1)).deleteRelatedData(user.getUserId());
        } finally {
            releaseFirstPurge.countDown();
            if (firstResult != null && !firstResult.isDone()) {
                firstResult.cancel(true);
            }
            if (secondResult != null && !secondResult.isDone()) {
                secondResult.cancel(true);
            }
            executor.shutdownNow();
            executor.awaitTermination(10, TimeUnit.SECONDS);
        }
    }

    private User createUser(String username) {
        return userRepository.save(TestDataUtil.createTestUser(username));
    }

    private Media createMedia(User owner, String key, MediaPurpose purpose) {
        return mediaRepository.save(Media.builder()
                .userId(owner.getUserId())
                .key(key)
                .type(key.endsWith(".pdf") ? "application/pdf" : "image/jpeg")
                .format(key.endsWith(".pdf") ? "pdf" : "jpg")
                .purpose(purpose)
                .fileSizeBytes(1024)
                .uploadedAt(Instant.now())
                .build());
    }

    private ActivityReaction createReaction(Activity activity, User reactor) {
        return activityReactionRepository.save(ActivityReaction.builder()
                .activityId(activity.getId())
                .userId(reactor.getUserId())
                .reactionType(ActivityReactionType.LIKE)
                .build());
    }

    private Notification createNotification(
            UUID initiatorId, UUID recipientId, String message, Map<String, Object> payload) {
        return notificationRepository.save(Notification.builder()
                .initiatorId(initiatorId)
                .recipientId(recipientId)
                .type(NotificationType.ACTIVITY_REACTION)
                .message(message)
                .status(NotificationStatus.UNREAD)
                .payload(new HashMap<>(payload))
                .build());
    }

    private void markDeletedAt(UUID userId, Instant deletedAt) {
        jdbcTemplate.update(
                "UPDATE users SET deleted_at = ? WHERE user_id = ?",
                Timestamp.from(deletedAt), userId);
    }

    private boolean waitUntilBlockedBy(int blockingBackendPid, Duration timeout) {
        Instant deadline = Instant.now().plus(timeout);
        while (Instant.now().isBefore(deadline)) {
            Boolean blocked = jdbcTemplate.queryForObject(
                    """
                    SELECT EXISTS (
                        SELECT 1
                        FROM pg_stat_activity activity
                        WHERE ? = ANY(pg_blocking_pids(activity.pid))
                    )
                    """,
                    Boolean.class,
                    blockingBackendPid);
            if (Boolean.TRUE.equals(blocked)) {
                return true;
            }
            LockSupport.parkNanos(Duration.ofMillis(20).toNanos());
        }
        return false;
    }

    private void assertGone(String table, String idColumn, UUID id) {
        assertEquals(0, rawCount(table, idColumn, id), table + " row should be physically deleted");
    }

    private int rawCount(String table, String idColumn, UUID id) {
        Integer count = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM " + table + " WHERE " + idColumn + " = ?",
                Integer.class,
                id);
        return count == null ? 0 : count;
    }

    private int tableRowCount(String table) {
        Integer count = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM " + table,
                Integer.class);
        return count == null ? 0 : count;
    }
}
