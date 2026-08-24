package com.example.fauna.demo;

import com.amazonaws.services.s3.AmazonS3;
import com.example.fauna.activity.model.dto.ShareActivityDTO;
import com.example.fauna.activity.service.contract.IActivityService;
import com.example.fauna.app.service.contract.IAppConfigService;
import com.example.fauna.chat.model.dto.SendMessageDTO;
import com.example.fauna.chat.model.entity.Message;
import com.example.fauna.chat.repository.MessageRepository;
import com.example.fauna.chat.service.contract.IChatService;
import com.example.fauna.chat.service.contract.IMessageService;
import com.example.fauna.notification.service.contract.INotificationService;
import com.example.fauna.partner.model.dto.CreatePartnerRequestDTO;
import com.example.fauna.partner.model.dto.PartnerCandidateDTO;
import com.example.fauna.partner.service.contract.IMatchmakingService;
import com.example.fauna.pet.model.entity.Pet;
import com.example.fauna.pet.model.enums.Gender;
import com.example.fauna.pet.model.enums.PetSpecies;
import com.example.fauna.pet.repository.PetRepository;
import com.example.fauna.pet.service.contract.IPetService;
import com.example.fauna.social.service.contract.ISocialService;
import com.example.fauna.support.IntegrationTestBase;
import com.example.fauna.user.model.entity.User;
import com.example.fauna.user.repository.UserRepository;
import com.example.fauna.user.service.contract.IUserService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.Mockito.clearInvocations;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;

class DemoDataSeedServiceIntegrationTest extends IntegrationTestBase {

    @Autowired private DemoDataSeedService seedService;
    @Autowired private UserRepository userRepository;
    @Autowired private PetRepository petRepository;
    @Autowired private MessageRepository messageRepository;
    @Autowired private AmazonS3 amazonS3;

    @MockitoSpyBean private IUserService userService;
    @MockitoSpyBean private IPetService petService;
    @MockitoSpyBean private ISocialService socialService;
    @MockitoSpyBean private IChatService chatService;
    @MockitoSpyBean private IMessageService messageService;
    @MockitoSpyBean private IMatchmakingService matchmakingService;
    @MockitoSpyBean private IActivityService activityService;
    @MockitoSpyBean private INotificationService notificationService;
    @MockitoSpyBean private IAppConfigService appConfigService;

    @Test
    void seed_usesBusinessServicesAndCreatesACompleteRerunnableWorld() throws Exception {
        User unrelatedUser = userRepository.saveAndFlush(User.builder()
                .username("outsideuser")
                .email("outside@example.com")
                .password(new BCryptPasswordEncoder(4).encode("OutsidePass123"))
                .name("Outside User")
                .verified(true)
                .isBlocked(false)
                .latitude(30.0)
                .longitude(31.0)
                .build());
        clearAllInvocations();

        DemoDataSeedService.SeedSummary firstRun = seedService.seed();

        assertThat(firstRun.skipped()).isFalse();
        assertThat(firstRun.counts()).isEqualTo(expectedCounts());
        assertExactPersistedCounts();
        assertDemoIdentitiesAreRealisticAndUnique();
        assertStatusDistributions();
        assertBusinessGraphIsConsistent();
        assertServiceLayerWasUsed();

        assertThat(userRepository.findById(unrelatedUser.getUserId())).isPresent();
        User firstDemoUser = userRepository.findByEmailIgnoreCase(DemoDataSeedService.PRIMARY_DEMO_EMAIL)
                .orElseThrow();
        assertThat(firstDemoUser.isVerified()).isTrue();
        assertThat(firstDemoUser.getUsername()).isEqualTo("ahmedhassan");
        assertThat(firstDemoUser.getName()).isEqualTo("Ahmed Hassan");
        assertThat(new BCryptPasswordEncoder().matches(
                DemoDataSeedService.LOCAL_DEMO_PASSWORD, firstDemoUser.getPassword())).isTrue();

        Map<UUID, String> ciphertextBeforeRerun = rawMessageContents();
        assertThat(ciphertextBeforeRerun).hasSize(250);
        assertThat(ciphertextBeforeRerun.values())
                .allMatch(content -> content.startsWith("enc:v1:"))
                .noneMatch(content -> content.equals("Hey! Your pet looks adorable."));
        assertThat(messageRepository.findAll())
                .extracting(Message::getContent)
                .contains("Hey! Your pet looks adorable.", "Absolutely. Talk to you soon!");

        assertThat(obtainAccessToken(
                DemoDataSeedService.PRIMARY_DEMO_EMAIL,
                DemoDataSeedService.LOCAL_DEMO_PASSWORD)).startsWith("Bearer ");
        Pet viewerPet = petRepository.findByUserId(firstDemoUser.getUserId()).stream()
                .filter(pet -> pet.getSpecies() == PetSpecies.CAT)
                .findFirst()
                .orElseThrow();
        List<PartnerCandidateDTO> candidates = matchmakingService
                .getFeed(firstDemoUser.getUserId(), viewerPet.getPetId(), 0, 20, true)
                .getContent();
        assertThat(candidates).isNotEmpty();
        assertThat(candidates).allSatisfy(candidate -> {
            assertThat(candidate.getOwnerId()).isNotEqualTo(firstDemoUser.getUserId());
            assertThat(candidate.getPet().getSpecies()).isEqualTo(PetSpecies.CAT);
            assertThat(candidate.getPet().getGender()).isEqualTo(Gender.FEMALE);
            assertThat(candidate.getDistanceKm()).isBetween(0.0, 100.0);
        });

        Map<String, Long> countsBeforeRerun = domainTableCounts();
        DemoDataSeedService.SeedSummary secondRun = seedService.seed();
        assertThat(secondRun.skipped()).isTrue();
        assertThat(domainTableCounts()).isEqualTo(countsBeforeRerun);
        assertThat(rawMessageContents()).isEqualTo(ciphertextBeforeRerun);
        verifyNoInteractions(emailService, amazonS3);
    }

    @Test
    void failureInsideAService_rollsBackTheWholeSeed() {
        doThrow(new IllegalStateException("forced seed failure"))
                .when(userService)
                .saveUser(argThat(user -> DemoDataSeedService.SECOND_DEMO_USERNAME.equals(user.getUsername())));

        assertThatThrownBy(seedService::seed)
                .isInstanceOf(IllegalStateException.class)
                .hasMessage("forced seed failure");

        assertThat(queryCount("SELECT COUNT(*) FROM users WHERE email LIKE '%@demo.petzania.invalid'"))
                .isZero();
        assertThat(queryCount("SELECT COUNT(*) FROM app_config WHERE config_key = 'demo-data.seed.v1'"))
                .isZero();
    }

    private void assertServiceLayerWasUsed() {
        verify(userService, times(40)).saveUser(any(User.class));
        verify(petService, times(80)).savePet(any(Pet.class));
        verify(socialService, times(120)).followUser(any(UUID.class), any(UUID.class));
        verify(socialService, times(5)).blockUser(any(UUID.class), any(UUID.class));
        verify(chatService, times(25)).createChatIfNotExists(any(UUID.class), any(UUID.class));
        verify(messageService, times(250)).sendMessage(any(SendMessageDTO.class), any(UUID.class));
        verify(messageService, times(50)).reactToMessage(any(UUID.class), any(UUID.class), any());
        verify(messageService, times(50)).markMessagesRead(any(UUID.class), any(UUID.class), any(UUID.class));
        verify(matchmakingService, times(15)).createRequest(any(UUID.class), any(CreatePartnerRequestDTO.class));
        verify(matchmakingService, times(8)).acceptRequest(any(UUID.class), any(UUID.class));
        verify(matchmakingService, times(2)).rejectRequest(any(UUID.class), any(UUID.class));
        verify(matchmakingService, times(3)).endMatch(any(UUID.class), any(UUID.class));
        verify(activityService, times(40)).share(any(UUID.class), any(ShareActivityDTO.class));
        verify(activityService, times(80)).react(any(UUID.class), any(UUID.class), any());
        verify(notificationService, times(14)).markAllRead(any(UUID.class));
        verify(appConfigService, times(1)).upsertConfig(any(), any(), any());
    }

    private void assertExactPersistedCounts() {
        assertThat(tableCount("users")).isEqualTo(41);
        assertThat(tableCount("pets")).isEqualTo(80);
        assertThat(tableCount("follows")).isEqualTo(120);
        assertThat(tableCount("blocks")).isEqualTo(5);
        assertThat(tableCount("chats")).isEqualTo(25);
        assertThat(tableCount("messages")).isEqualTo(250);
        assertThat(tableCount("pet_partner_requests")).isEqualTo(15);
        assertThat(tableCount("pet_matches")).isEqualTo(8);
        assertThat(tableCount("activities")).isEqualTo(40);
        assertThat(tableCount("activity_reactions")).isEqualTo(80);
        assertThat(tableCount("notifications")).isEqualTo(234);
    }

    private void assertStatusDistributions() {
        assertThat(queryCount("SELECT COUNT(*) FROM pet_partner_requests WHERE status='ACCEPTED'")).isEqualTo(8);
        assertThat(queryCount("SELECT COUNT(*) FROM pet_partner_requests WHERE status='PENDING'")).isEqualTo(3);
        assertThat(queryCount("SELECT COUNT(*) FROM pet_partner_requests WHERE status='REJECTED'")).isEqualTo(2);
        assertThat(queryCount("SELECT COUNT(*) FROM pet_partner_requests WHERE status='CANCELLED'")).isEqualTo(2);
        assertThat(queryCount("SELECT COUNT(*) FROM pet_matches WHERE ended_at IS NULL")).isEqualTo(5);
        assertThat(queryCount("SELECT COUNT(*) FROM pet_matches WHERE ended_at IS NOT NULL")).isEqualTo(3);
        assertThat(queryCount("SELECT COUNT(*) FROM messages WHERE status='READ'")).isEqualTo(200);
        assertThat(queryCount("SELECT COUNT(*) FROM messages WHERE status='SENT'")).isEqualTo(50);
        assertThat(queryCount("SELECT COUNT(*) FROM messages WHERE reaction_type IS NOT NULL")).isEqualTo(50);
        assertThat(queryCount("SELECT COUNT(*) FROM activities WHERE type='NEW_PET'")).isEqualTo(18);
        assertThat(queryCount("SELECT COUNT(*) FROM activities WHERE type='MATCHED'")).isEqualTo(16);
        assertThat(queryCount("SELECT COUNT(*) FROM activities WHERE type='RELATIONSHIP_ENDED'")).isEqualTo(6);
        assertThat(queryCount("SELECT COUNT(*) FROM notifications WHERE status='READ'")).isPositive();
        assertThat(queryCount("SELECT COUNT(*) FROM notifications WHERE status='UNREAD'")).isPositive();
    }

    private void assertDemoIdentitiesAreRealisticAndUnique() {
        String demoUsers = "email LIKE '%@demo.petzania.invalid'";
        assertThat(queryCount("SELECT COUNT(*) FROM users WHERE " + demoUsers)).isEqualTo(40);
        assertThat(queryCount("SELECT COUNT(DISTINCT LOWER(username)) FROM users WHERE " + demoUsers)).isEqualTo(40);
        assertThat(queryCount("SELECT COUNT(DISTINCT LOWER(email)) FROM users WHERE " + demoUsers)).isEqualTo(40);
        assertThat(queryCount("SELECT COUNT(DISTINCT LOWER(name)) FROM users WHERE " + demoUsers)).isEqualTo(40);
        assertThat(queryCount("SELECT COUNT(DISTINCT bio) FROM users WHERE " + demoUsers)).isEqualTo(40);
        assertThat(queryCount("""
                SELECT COUNT(*) FROM users
                WHERE email LIKE '%@demo.petzania.invalid'
                  AND (username !~ '^[A-Za-z0-9]+$' OR name IS NULL OR name NOT LIKE '% %'
                       OR name LIKE 'Demo User %')
                """)).isZero();
        assertThat(queryCount("""
                SELECT COUNT(DISTINCT LOWER(p.name)) FROM pets p
                JOIN users u ON u.user_id=p.user_id
                WHERE p.deleted_at IS NULL AND u.deleted_at IS NULL
                  AND u.email LIKE '%@demo.petzania.invalid'
                """)).isEqualTo(80);
        assertThat(queryCount("""
                SELECT COUNT(*) FROM pets p
                JOIN users u ON u.user_id=p.user_id
                WHERE p.deleted_at IS NULL AND u.deleted_at IS NULL
                  AND u.email LIKE '%@demo.petzania.invalid'
                  AND (p.name ~ '^(Cat|Dog) [0-9]+$' OR p.description NOT LIKE '%' || p.name || '%')
                """)).isZero();
    }

    private void assertBusinessGraphIsConsistent() {
        assertThat(queryCount("""
                SELECT COUNT(*) FROM follows f
                JOIN blocks b ON b.deleted_at IS NULL
                  AND ((b.blocker_id=f.follower_id AND b.blocked_id=f.followed_id)
                    OR (b.blocker_id=f.followed_id AND b.blocked_id=f.follower_id))
                WHERE f.deleted_at IS NULL
                """)).isZero();
        assertThat(queryCount("""
                SELECT COUNT(*) FROM chats c
                WHERE c.deleted_at IS NULL AND (c.user1_id=c.user2_id
                  OR (SELECT MAX(m.sent_at) FROM messages m
                      WHERE m.chat_id=c.chat_id AND m.deleted_at IS NULL) IS NULL
                  OR c.last_message_timestamp IS NULL
                  OR c.last_message_timestamp > (SELECT MAX(m.sent_at) FROM messages m
                      WHERE m.chat_id=c.chat_id AND m.deleted_at IS NULL)
                  OR c.last_message_timestamp < (SELECT MAX(m.sent_at) FROM messages m
                      WHERE m.chat_id=c.chat_id AND m.deleted_at IS NULL) - INTERVAL '1 second')
                """)).isZero();
        assertThat(queryCount("""
                SELECT COUNT(*) FROM messages m JOIN chats c ON c.chat_id=m.chat_id
                WHERE m.deleted_at IS NULL AND m.sender_id NOT IN (c.user1_id,c.user2_id)
                """)).isZero();
        assertThat(queryCount("""
                SELECT COUNT(*) FROM pet_partner_requests r
                JOIN pets fp ON fp.pet_id=r.from_pet_id
                JOIN pets tp ON tp.pet_id=r.to_pet_id
                WHERE r.from_owner_id<>fp.user_id OR r.to_owner_id<>tp.user_id
                  OR r.from_owner_id=r.to_owner_id OR fp.species<>tp.species OR fp.gender=tp.gender
                """)).isZero();
        assertThat(queryCount("""
                SELECT COUNT(*) FROM pet_partner_requests r
                WHERE r.status='ACCEPTED' AND NOT EXISTS (
                  SELECT 1 FROM pet_matches m
                  WHERE (m.pet_a_id=r.from_pet_id AND m.pet_b_id=r.to_pet_id)
                     OR (m.pet_a_id=r.to_pet_id AND m.pet_b_id=r.from_pet_id))
                """)).isZero();
        assertThat(queryCount("""
                SELECT COUNT(*) FROM pet_partner_requests r1
                JOIN pet_partner_requests r2
                  ON r1.from_pet_id=r2.to_pet_id AND r1.to_pet_id=r2.from_pet_id AND r1.id<r2.id
                WHERE r1.status='PENDING' AND r2.status='PENDING'
                """)).isZero();
        assertThat(queryCount("""
                SELECT COUNT(*) FROM (
                  SELECT pet_id FROM (
                    SELECT pet_a_id AS pet_id FROM pet_matches WHERE ended_at IS NULL
                    UNION ALL
                    SELECT pet_b_id AS pet_id FROM pet_matches WHERE ended_at IS NULL
                  ) live GROUP BY pet_id HAVING COUNT(*)>1
                ) duplicate_live_pet
                """)).isZero();
        assertThat(queryCount("""
                SELECT COUNT(*) FROM activities a
                LEFT JOIN pets subject ON subject.pet_id=a.subject_pet_id
                LEFT JOIN pets partner ON partner.pet_id=a.partner_pet_id
                LEFT JOIN pet_matches m ON m.id=a.match_id
                WHERE a.deleted_at IS NULL AND (
                  (a.type='NEW_PET' AND (subject.pet_id IS NULL OR subject.user_id<>a.author_id
                    OR a.match_id IS NOT NULL OR a.partner_pet_id IS NOT NULL OR a.partner_owner_id IS NOT NULL))
                  OR (a.type IN ('MATCHED','RELATIONSHIP_ENDED') AND
                    (m.id IS NULL OR subject.pet_id IS NULL OR partner.pet_id IS NULL
                      OR a.partner_owner_id IS NULL OR subject.user_id<>a.author_id
                      OR partner.user_id<>a.partner_owner_id
                      OR NOT ((m.pet_a_id=a.subject_pet_id AND m.pet_b_id=a.partner_pet_id)
                           OR (m.pet_b_id=a.subject_pet_id AND m.pet_a_id=a.partner_pet_id))
                      OR (a.type='RELATIONSHIP_ENDED' AND m.ended_at IS NULL))))
                """)).isZero();
        assertThat(queryCount("""
                SELECT COUNT(*) FROM notifications n
                LEFT JOIN users initiator ON initiator.user_id=n.initiator_id
                LEFT JOIN users recipient ON recipient.user_id=n.recipient_id
                WHERE n.deleted_at IS NULL AND (initiator.user_id IS NULL OR recipient.user_id IS NULL)
                """)).isZero();
    }

    private void clearAllInvocations() {
        clearInvocations(
                emailService, amazonS3, userService, petService, socialService, chatService,
                messageService, matchmakingService, activityService, notificationService, appConfigService);
    }

    private Map<String, Integer> expectedCounts() {
        return Map.ofEntries(
                Map.entry("users", 40), Map.entry("pets", 80), Map.entry("follows", 120),
                Map.entry("blocks", 5), Map.entry("chats", 25), Map.entry("messages", 250),
                Map.entry("partnerRequests", 15), Map.entry("matches", 8),
                Map.entry("activities", 40), Map.entry("reactions", 80),
                Map.entry("notifications", 234));
    }

    private long tableCount(String table) {
        return queryCount("SELECT COUNT(*) FROM " + table);
    }

    private long queryCount(String sql) {
        Long count = jdbcTemplate.queryForObject(sql, Long.class);
        return count == null ? 0 : count;
    }

    private Map<UUID, String> rawMessageContents() {
        return jdbcTemplate.query(
                "SELECT message_id,content FROM messages ORDER BY message_id",
                resultSet -> {
                    Map<UUID, String> values = new LinkedHashMap<>();
                    while (resultSet.next()) {
                        values.put(resultSet.getObject("message_id", UUID.class), resultSet.getString("content"));
                    }
                    return values;
                });
    }

    private Map<String, Long> domainTableCounts() {
        Map<String, Long> counts = new LinkedHashMap<>();
        for (String table : List.of(
                "users", "pets", "follows", "blocks", "chats", "messages",
                "pet_partner_requests", "pet_matches", "activities",
                "activity_reactions", "notifications")) {
            counts.put(table, tableCount(table));
        }
        return counts;
    }
}
