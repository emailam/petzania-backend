package com.example.fauna.demo;

import com.example.fauna.activity.model.dto.ActivityDTO;
import com.example.fauna.activity.model.dto.ShareActivityDTO;
import com.example.fauna.activity.model.enums.ActivityReactionType;
import com.example.fauna.activity.model.enums.ActivityType;
import com.example.fauna.activity.service.contract.IActivityService;
import com.example.fauna.app.repository.AppConfigRepository;
import com.example.fauna.app.service.contract.IAppConfigService;
import com.example.fauna.chat.model.dto.ChatDTO;
import com.example.fauna.chat.model.dto.MessageDTO;
import com.example.fauna.chat.model.dto.SendMessageDTO;
import com.example.fauna.chat.model.enums.MessageReact;
import com.example.fauna.chat.service.contract.IChatService;
import com.example.fauna.chat.service.contract.IMessageService;
import com.example.fauna.notification.service.contract.INotificationService;
import com.example.fauna.partner.model.dto.CreatePartnerRequestDTO;
import com.example.fauna.partner.model.dto.PartnerRequestDTO;
import com.example.fauna.partner.service.contract.IMatchmakingService;
import com.example.fauna.pet.model.entity.Pet;
import com.example.fauna.pet.model.enums.CatBreed;
import com.example.fauna.pet.model.enums.DogBreed;
import com.example.fauna.pet.model.enums.Gender;
import com.example.fauna.pet.model.enums.PetSpecies;
import com.example.fauna.pet.service.contract.IPetService;
import com.example.fauna.social.service.contract.ISocialService;
import com.example.fauna.user.model.entity.User;
import com.example.fauna.user.repository.UserRepository;
import com.example.fauna.user.service.contract.IUserService;
import com.fasterxml.jackson.databind.node.JsonNodeFactory;
import com.fasterxml.jackson.databind.node.ObjectNode;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Creates one fixed, connected demo world through the real business services.
 * Only locking, collision checks, verification, and the version marker access persistence directly.
 */
@Service
@RequiredArgsConstructor
public class DemoDataSeedService {

    public static final String MARKER_KEY = "demo-data.seed.v1";
    public static final String LOCAL_DEMO_PASSWORD = "DemoPass123";

    static final String DEMO_EMAIL_SUFFIX = "@demo.petzania.invalid";

    private static final List<DemoIdentity> DEMO_IDENTITIES = List.of(
            identity("Ahmed Hassan", "ahmedhassan", "ahmed.hassan", "Leo", "Luna"),
            identity("Mariam Adel", "mariamadel", "mariam.adel", "Nala", "Max"),
            identity("Youssef Samir", "youssefsamir", "youssef.samir", "Simba", "Daisy"),
            identity("Nour Khaled", "nourkhaled", "nour.khaled", "Cleo", "Rocky"),
            identity("Omar Fathy", "omarfathy", "omar.fathy", "Milo", "Bella"),
            identity("Salma Nabil", "salmanabil", "salma.nabil", "Misty", "Bruno"),
            identity("Karim Mostafa", "karimmostafa", "karim.mostafa", "Oscar", "Rosie"),
            identity("Farah Emad", "farahemad", "farah.emad", "Lily", "Cooper"),
            identity("Ziad Hany", "ziadhany", "ziad.hany", "Felix", "Coco"),
            identity("Hana Tarek", "hanatarek", "hana.tarek", "Willow", "Toby"),
            identity("Ali Mahmoud", "alimahmoud", "ali.mahmoud", "Jasper", "Ruby"),
            identity("Dina Ashraf", "dinaashraf", "dina.ashraf", "Phoebe", "Rex"),
            identity("Mohamed Essam", "mohamedessam", "mohamed.essam", "Theo", "Molly"),
            identity("Layla Wael", "laylawael", "layla.wael", "Ivy", "Bailey"),
            identity("Adam Magdy", "adammagdy", "adam.magdy", "Loki", "Pepper"),
            identity("Yasmin Rami", "yasminrami", "yasmin.rami", "Olive", "Charlie"),
            identity("Mahmoud Amr", "mahmoudamr", "mahmoud.amr", "Archie", "Sandy"),
            identity("Reem Sherif", "reemsherif", "reem.sherif", "Pearl", "Duke"),
            identity("Seif Ayman", "seifayman", "seif.ayman", "Salem", "Millie"),
            identity("Malak Hesham", "malakhesham", "malak.hesham", "Hazel", "Finn"),
            identity("Daniel Carter", "danielcarter", "daniel.carter", "Atlas", "Skye"),
            identity("Sofia Bennett", "sofiabennett", "sofia.bennett", "Poppy", "Winston"),
            identity("Lucas Martin", "lucasmartin", "lucas.martin", "Hugo", "Amber"),
            identity("Emma Wilson", "emmawilson", "emma.wilson", "Suki", "Murphy"),
            identity("Ethan Moore", "ethanmoore", "ethan.moore", "Merlin", "Stella"),
            identity("Olivia Taylor", "oliviataylor", "olivia.taylor", "Mabel", "Baxter"),
            identity("Noah Anderson", "noahanderson", "noah.anderson", "Cosmo", "Honey"),
            identity("Ava Thompson", "avathompson", "ava.thompson", "Trixie", "Marley"),
            identity("Liam Walker", "liamwalker", "liam.walker", "Ziggy", "Bonnie"),
            identity("Mia Roberts", "miaroberts", "mia.roberts", "Maisie", "Otis"),
            identity("Rania Saeed", "raniasaeed", "rania.saeed", "Romeo", "Penny"),
            identity("Fares Gamal", "faresgamal", "fares.gamal", "Zoya", "Hunter"),
            identity("Amira Fouad", "amirafouad", "amira.fouad", "Benny", "Gigi"),
            identity("Basel Reda", "baselreda", "basel.reda", "Kiki", "Dexter"),
            identity("Hager Sameh", "hagersameh", "hager.sameh", "Louie", "Maple"),
            identity("Marwan Osama", "marwanosama", "marwan.osama", "Gracie", "Zeus"),
            identity("Jana Ehab", "janaehab", "jana.ehab", "Alfie", "Roxy"),
            identity("Abdelrahman Atef", "abdelrahmanatef", "abdelrahman.atef", "Delilah", "Apollo"),
            identity("Laila Maged", "lailamaged", "laila.maged", "Chester", "Winnie"),
            identity("Mina George", "minageorge", "mina.george", "Esme", "Ace"));

    public static final String PRIMARY_DEMO_EMAIL = DEMO_IDENTITIES.get(0).email();
    static final String SECOND_DEMO_USERNAME = DEMO_IDENTITIES.get(1).username();

    private static final long ADVISORY_LOCK_ID = 7_390_221_841L;
    private static final int USER_COUNT = DEMO_IDENTITIES.size();
    private static final int EXPECTED_PET_COUNT = 80;
    private static final int EXPECTED_FOLLOW_COUNT = 120;
    private static final int EXPECTED_BLOCK_COUNT = 5;
    private static final int EXPECTED_CHAT_COUNT = 25;
    private static final int EXPECTED_MESSAGE_COUNT = 250;
    private static final int EXPECTED_REQUEST_COUNT = 15;
    private static final int EXPECTED_MATCH_COUNT = 8;
    private static final int EXPECTED_ACTIVITY_COUNT = 40;
    private static final int EXPECTED_REACTION_COUNT = 80;
    private static final int EXPECTED_NOTIFICATION_COUNT = 234;

    private static final String DEMO_USER_IDS_SQL = """
            SELECT user_id FROM users
            WHERE deleted_at IS NULL
              AND email LIKE '%@demo.petzania.invalid'
            """;

    private static final String[] MESSAGE_TEXTS = {
            "Hey! Your pet looks adorable.",
            "Thank you! Yours looks amazing too.",
            "How has your week been?",
            "Pretty good, we went for a long walk today.",
            "That sounds fun. Mine loves meeting new friends.",
            "Same here! They would probably get along well.",
            "Do you usually visit parks around Cairo?",
            "Yes, mostly on weekends when it is quieter.",
            "Great, let us keep in touch here.",
            "Absolutely. Talk to you soon!"
    };

    private final IUserService userService;
    private final IPetService petService;
    private final ISocialService socialService;
    private final IChatService chatService;
    private final IMessageService messageService;
    private final IMatchmakingService matchmakingService;
    private final IActivityService activityService;
    private final INotificationService notificationService;
    private final IAppConfigService appConfigService;
    private final UserRepository userRepository;
    private final AppConfigRepository appConfigRepository;
    private final JdbcTemplate jdbcTemplate;

    @Value("${fauna.demo-data.password:}")
    private String demoPassword;

    @Transactional
    public SeedSummary seed() {
        acquireSeedLock();

        if (appConfigRepository.existsById(MARKER_KEY)) {
            return SeedSummary.skippedResult();
        }
        if (reservedIdentityExists()) {
            throw new IllegalStateException(
                    "Reserved demo accounts exist without a completed demo-data marker. "
                            + "Use an empty database before enabling demo data again.");
        }
        validatePassword();

        List<User> users = seedUsers();
        SeededPets pets = seedPets(users);
        seedFollows(users);
        seedBlocks(users);
        seedChatsAndMessages(users);
        PartnerData partnerData = seedPartnerRequestsAndMatches(pets);
        List<ActivityDTO> activities = seedActivitiesAndEndedMatches(pets, partnerData);
        seedActivityReactions(users, activities);
        markSomeNotificationsRead(users);

        verifyCompletedWorld();
        saveCompletionMarker();
        return SeedSummary.completedResult();
    }

    private void acquireSeedLock() {
        jdbcTemplate.execute("SELECT pg_advisory_xact_lock(" + ADVISORY_LOCK_ID + ")");
    }

    private boolean reservedIdentityExists() {
        for (DemoIdentity identity : DEMO_IDENTITIES) {
            if (userRepository.existsByUsernameIncludingDeleted(identity.username())
                    || userRepository.existsByEmailIncludingDeleted(identity.email())) {
                return true;
            }
        }
        return queryCount("""
                SELECT COUNT(*) FROM users
                WHERE username ~* '^petzdemo(0[1-9]|[1-3][0-9]|40)$'
                   OR email ~* '^petzdemo(0[1-9]|[1-3][0-9]|40)@petzania[.]invalid$'
                """) > 0;
    }

    private void validatePassword() {
        if (demoPassword == null || demoPassword.length() < 8) {
            throw new IllegalStateException(
                    "DEMO_DATA_PASSWORD must be configured with at least 8 characters when demo data is enabled.");
        }
    }

    private List<User> seedUsers() {
        List<User> users = new ArrayList<>(USER_COUNT);
        for (int index = 0; index < USER_COUNT; index++) {
            DemoIdentity identity = DEMO_IDENTITIES.get(index);
            users.add(userService.saveUser(User.builder()
                    .username(identity.username())
                    .email(identity.email())
                    .password(demoPassword)
                    .name(identity.displayName())
                    .bio("Sharing life in Cairo with " + identity.catName() + " and "
                            + identity.dogName() + ". Always happy to meet responsible pet parents.")
                    .verified(true)
                    .isBlocked(false)
                    .latitude(30.020 + (index % 8) * 0.006)
                    .longitude(31.200 + (index / 8) * 0.008)
                    .build()));
        }
        return users;
    }

    private SeededPets seedPets(List<User> users) {
        List<Pet> cats = new ArrayList<>(USER_COUNT);
        List<Pet> dogs = new ArrayList<>(USER_COUNT);
        LocalDate today = LocalDate.now();

        for (int index = 0; index < USER_COUNT; index++) {
            DemoIdentity identity = DEMO_IDENTITIES.get(index);
            cats.add(petService.savePet(Pet.builder()
                    .name(identity.catName())
                    .description(identity.catName() + " is playful, friendly, and curious about other cats.")
                    .gender(index % 2 == 0 ? Gender.MALE : Gender.FEMALE)
                    .dateOfBirth(today.minusYears(1 + index % 5).minusDays(index * 3L))
                    .breed(CatBreed.values()[(index / 2) % CatBreed.values().length].name())
                    .species(PetSpecies.CAT)
                    .myVaccinesMediaIds(new ArrayList<>())
                    .myPicturesMediaIds(new ArrayList<>())
                    .userId(users.get(index).getUserId())
                    .build()));
            dogs.add(petService.savePet(Pet.builder()
                    .name(identity.dogName())
                    .description(identity.dogName() + " is energetic, gentle, and always ready for a walk.")
                    .gender(index % 2 == 0 ? Gender.FEMALE : Gender.MALE)
                    .dateOfBirth(today.minusYears(1 + (index + 2) % 6).minusDays(index * 2L))
                    .breed(DogBreed.values()[(index / 2) % DogBreed.values().length].name())
                    .species(PetSpecies.DOG)
                    .myVaccinesMediaIds(new ArrayList<>())
                    .myPicturesMediaIds(new ArrayList<>())
                    .userId(users.get(index).getUserId())
                    .build()));
        }
        return new SeededPets(cats, dogs);
    }

    private void seedFollows(List<User> users) {
        for (int followerIndex = 0; followerIndex < USER_COUNT; followerIndex++) {
            for (int offset = 1; offset <= 3; offset++) {
                socialService.followUser(
                        users.get(followerIndex).getUserId(),
                        users.get((followerIndex + offset) % USER_COUNT).getUserId());
            }
        }
    }

    private void seedBlocks(List<User> users) {
        for (int blockerIndex = 30; blockerIndex < 35; blockerIndex++) {
            socialService.blockUser(
                    users.get(blockerIndex).getUserId(),
                    users.get(blockerIndex + 5).getUserId());
        }
    }

    private void seedChatsAndMessages(List<User> users) {
        for (int chatIndex = 0; chatIndex < EXPECTED_CHAT_COUNT; chatIndex++) {
            User user1 = users.get(chatIndex);
            User user2 = users.get((chatIndex + 7) % USER_COUNT);
            ChatDTO chat = chatService.createChatIfNotExists(user1.getUserId(), user2.getUserId());
            List<MessageDTO> messages = new ArrayList<>(MESSAGE_TEXTS.length);

            for (int messageIndex = 0; messageIndex < MESSAGE_TEXTS.length; messageIndex++) {
                UUID senderId = messageIndex % 2 == 0 ? user1.getUserId() : user2.getUserId();
                messages.add(messageService.sendMessage(SendMessageDTO.builder()
                        .chatId(chat.getChatId())
                        .clientMessageId(UUID.randomUUID())
                        .content(MESSAGE_TEXTS[messageIndex])
                        .isFile(false)
                        .build(), senderId));
            }

            messageService.reactToMessage(
                    messages.get(2).getMessageId(), user2.getUserId(),
                    MessageReact.values()[chatIndex % MessageReact.values().length]);
            messageService.reactToMessage(
                    messages.get(6).getMessageId(), user2.getUserId(),
                    MessageReact.values()[(chatIndex + 1) % MessageReact.values().length]);

            messageService.markMessagesRead(
                    chat.getChatId(), messages.get(7).getMessageId(), user1.getUserId());
            messageService.markMessagesRead(
                    chat.getChatId(), messages.get(6).getMessageId(), user2.getUserId());
        }
    }

    private PartnerData seedPartnerRequestsAndMatches(SeededPets pets) {
        List<PetPair> matchPairs = List.of(
                pair(pets.cats(), 16, 17),
                pair(pets.cats(), 18, 19),
                pair(pets.cats(), 20, 21),
                pair(pets.cats(), 22, 23),
                pair(pets.dogs(), 24, 25),
                pair(pets.dogs(), 26, 27),
                pair(pets.dogs(), 28, 29),
                pair(pets.dogs(), 30, 31));
        List<MatchScenario> matches = new ArrayList<>(EXPECTED_MATCH_COUNT);

        for (int index = 0; index < matchPairs.size(); index++) {
            PetPair pair = matchPairs.get(index);
            if (index == 0) {
                createRequest(new PetPair(pair.from(), pets.cats().get(15)));
            } else if (index == 4) {
                createRequest(new PetPair(pair.from(), pets.dogs().get(23)));
            }

            PartnerRequestDTO request = createRequest(pair);
            matchmakingService.acceptRequest(pair.to().getUserId(), request.getRequestId());
            UUID matchId = matchmakingService
                    .getMatches(pair.from().getUserId(), pair.from().getPetId())
                    .stream()
                    .filter(match -> match.getPartnerPet().getPetId().equals(pair.to().getPetId()))
                    .findFirst()
                    .orElseThrow(() -> new IllegalStateException("Accepted demo match was not created"))
                    .getMatchId();
            matches.add(new MatchScenario(pair, matchId, index >= 5));
        }

        createRequest(pair(pets.cats(), 6, 7));
        createRequest(pair(pets.dogs(), 8, 9));
        createRequest(pair(pets.cats(), 10, 11));

        PartnerRequestDTO rejectedDogRequest = createRequest(pair(pets.dogs(), 12, 13));
        matchmakingService.rejectRequest(
                rejectedDogRequest.getToOwnerId(), rejectedDogRequest.getRequestId());
        PartnerRequestDTO rejectedCatRequest = createRequest(pair(pets.cats(), 14, 15));
        matchmakingService.rejectRequest(
                rejectedCatRequest.getToOwnerId(), rejectedCatRequest.getRequestId());

        return new PartnerData(matches);
    }

    private PartnerRequestDTO createRequest(PetPair pair) {
        return matchmakingService.createRequest(
                pair.from().getUserId(),
                CreatePartnerRequestDTO.builder()
                        .fromPetId(pair.from().getPetId())
                        .toPetId(pair.to().getPetId())
                        .build());
    }

    private List<ActivityDTO> seedActivitiesAndEndedMatches(SeededPets pets, PartnerData partnerData) {
        List<ActivityDTO> activities = new ArrayList<>(EXPECTED_ACTIVITY_COUNT);

        for (int index = 0; index < 18; index++) {
            Pet pet = pets.cats().get(index);
            activities.add(activityService.share(
                    pet.getUserId(),
                    ShareActivityDTO.builder()
                            .type(ActivityType.NEW_PET)
                            .subjectPetId(pet.getPetId())
                            .build()));
        }

        for (MatchScenario scenario : partnerData.matches()) {
            activities.add(shareMatchActivity(
                    scenario.pair().from().getUserId(), ActivityType.MATCHED, scenario.matchId()));
            activities.add(shareMatchActivity(
                    scenario.pair().to().getUserId(), ActivityType.MATCHED, scenario.matchId()));
        }

        for (MatchScenario scenario : partnerData.matches()) {
            if (!scenario.endAfterSharing()) {
                continue;
            }
            matchmakingService.endMatch(scenario.pair().from().getUserId(), scenario.matchId());
            activities.add(shareMatchActivity(
                    scenario.pair().from().getUserId(), ActivityType.RELATIONSHIP_ENDED, scenario.matchId()));
            activities.add(shareMatchActivity(
                    scenario.pair().to().getUserId(), ActivityType.RELATIONSHIP_ENDED, scenario.matchId()));
        }

        return activities;
    }

    private ActivityDTO shareMatchActivity(UUID ownerId, ActivityType type, UUID matchId) {
        return activityService.share(
                ownerId,
                ShareActivityDTO.builder()
                        .type(type)
                        .matchId(matchId)
                        .build());
    }

    private void seedActivityReactions(List<User> users, List<ActivityDTO> activities) {
        Map<UUID, Integer> userIndexes = new LinkedHashMap<>();
        for (int index = 0; index < users.size(); index++) {
            userIndexes.put(users.get(index).getUserId(), index);
        }

        ActivityReactionType[] types = ActivityReactionType.values();
        for (int activityIndex = 0; activityIndex < activities.size(); activityIndex++) {
            ActivityDTO activity = activities.get(activityIndex);
            int authorIndex = userIndexes.get(activity.getAuthor().getUserId());
            List<Integer> reactors = findReactors(authorIndex);
            for (int reactorOffset = 0; reactorOffset < reactors.size(); reactorOffset++) {
                activityService.react(
                        users.get(reactors.get(reactorOffset)).getUserId(),
                        activity.getActivityId(),
                        types[(activityIndex + reactorOffset) % types.length]);
            }
        }
    }

    private List<Integer> findReactors(int authorIndex) {
        List<Integer> reactors = new ArrayList<>(2);
        int candidate = (authorIndex + 5) % USER_COUNT;
        while (reactors.size() < 2) {
            if (candidate != authorIndex
                    && !reactors.contains(candidate)
                    && !isBlockedPair(authorIndex, candidate)) {
                reactors.add(candidate);
            }
            candidate = (candidate + 1) % USER_COUNT;
        }
        return reactors;
    }

    private boolean isBlockedPair(int first, int second) {
        for (int blocker = 30; blocker < 35; blocker++) {
            int blocked = blocker + 5;
            if ((first == blocker && second == blocked) || (first == blocked && second == blocker)) {
                return true;
            }
        }
        return false;
    }

    private void markSomeNotificationsRead(List<User> users) {
        for (int index = 0; index < users.size(); index += 3) {
            notificationService.markAllRead(users.get(index).getUserId());
        }
    }

    private void verifyCompletedWorld() {
        appConfigRepository.flush();

        verifyCount("users", USER_COUNT, "SELECT COUNT(*) FROM (" + DEMO_USER_IDS_SQL + ") demo_users");
        verifyCount("pets", EXPECTED_PET_COUNT, """
                SELECT COUNT(*) FROM pets
                WHERE deleted_at IS NULL AND user_id IN (
                """ + DEMO_USER_IDS_SQL + ")");
        verifyCount("follows", EXPECTED_FOLLOW_COUNT, """
                SELECT COUNT(*) FROM follows
                WHERE deleted_at IS NULL
                  AND follower_id IN (
                """ + DEMO_USER_IDS_SQL + ") AND followed_id IN (" + DEMO_USER_IDS_SQL + ")");
        verifyCount("blocks", EXPECTED_BLOCK_COUNT, """
                SELECT COUNT(*) FROM blocks
                WHERE deleted_at IS NULL
                  AND blocker_id IN (
                """ + DEMO_USER_IDS_SQL + ") AND blocked_id IN (" + DEMO_USER_IDS_SQL + ")");
        verifyCount("chats", EXPECTED_CHAT_COUNT, """
                SELECT COUNT(*) FROM chats
                WHERE deleted_at IS NULL
                  AND user1_id IN (
                """ + DEMO_USER_IDS_SQL + ") AND user2_id IN (" + DEMO_USER_IDS_SQL + ")");
        verifyCount("messages", EXPECTED_MESSAGE_COUNT, """
                SELECT COUNT(*) FROM messages m
                JOIN chats c ON c.chat_id = m.chat_id
                WHERE m.deleted_at IS NULL AND c.deleted_at IS NULL
                  AND c.user1_id IN (
                """ + DEMO_USER_IDS_SQL + ") AND c.user2_id IN (" + DEMO_USER_IDS_SQL + ")");
        verifyCount("partner requests", EXPECTED_REQUEST_COUNT, """
                SELECT COUNT(*) FROM pet_partner_requests
                WHERE from_owner_id IN (
                """ + DEMO_USER_IDS_SQL + ") AND to_owner_id IN (" + DEMO_USER_IDS_SQL + ")");
        verifyCount("matches", EXPECTED_MATCH_COUNT, """
                SELECT COUNT(*) FROM pet_matches m
                JOIN pets a ON a.pet_id = m.pet_a_id
                JOIN pets b ON b.pet_id = m.pet_b_id
                WHERE m.deleted_at IS NULL
                  AND a.user_id IN (
                """ + DEMO_USER_IDS_SQL + ") AND b.user_id IN (" + DEMO_USER_IDS_SQL + ")");
        verifyCount("activities", EXPECTED_ACTIVITY_COUNT, """
                SELECT COUNT(*) FROM activities
                WHERE deleted_at IS NULL AND author_id IN (
                """ + DEMO_USER_IDS_SQL + ")");
        verifyCount("activity reactions", EXPECTED_REACTION_COUNT, """
                SELECT COUNT(*) FROM activity_reactions r
                JOIN activities a ON a.id = r.activity_id
                WHERE r.deleted_at IS NULL AND a.deleted_at IS NULL
                  AND a.author_id IN (
                """ + DEMO_USER_IDS_SQL + ")");
        verifyCount("notifications", EXPECTED_NOTIFICATION_COUNT, """
                SELECT COUNT(*) FROM notifications
                WHERE deleted_at IS NULL
                  AND initiator_id IN (
                """ + DEMO_USER_IDS_SQL + ") AND recipient_id IN (" + DEMO_USER_IDS_SQL + ")");

        verifyCount("accepted requests", 8, demoRequestStatusSql("ACCEPTED"));
        verifyCount("pending requests", 3, demoRequestStatusSql("PENDING"));
        verifyCount("rejected requests", 2, demoRequestStatusSql("REJECTED"));
        verifyCount("cancelled requests", 2, demoRequestStatusSql("CANCELLED"));
        verifyCount("active matches", 5, demoMatchStatusSql(true));
        verifyCount("ended matches", 3, demoMatchStatusSql(false));
        verifyCount("read messages", 200, demoMessageStatusSql("READ"));
        verifyCount("sent messages", 50, demoMessageStatusSql("SENT"));
        verifyCount("message reactions", 50, demoMessageReactionSql());
        verifyCount("new-pet activities", 18, demoActivityTypeSql("NEW_PET"));
        verifyCount("matched activities", 16, demoActivityTypeSql("MATCHED"));
        verifyCount("ended activities", 6, demoActivityTypeSql("RELATIONSHIP_ENDED"));
        verifyCount("unencrypted messages", 0, demoUnencryptedMessageSql());

        long readNotifications = queryCount(demoNotificationStatusSql("READ"));
        long unreadNotifications = queryCount(demoNotificationStatusSql("UNREAD"));
        if (readNotifications == 0 || unreadNotifications == 0
                || readNotifications + unreadNotifications != EXPECTED_NOTIFICATION_COUNT) {
            throw new IllegalStateException("Demo notification READ/UNREAD distribution is invalid");
        }
    }

    private String demoRequestStatusSql(String status) {
        return "SELECT COUNT(*) FROM pet_partner_requests WHERE status = '" + status
                + "' AND from_owner_id IN (" + DEMO_USER_IDS_SQL + ")"
                + " AND to_owner_id IN (" + DEMO_USER_IDS_SQL + ")";
    }

    private String demoMatchStatusSql(boolean active) {
        return """
                SELECT COUNT(*) FROM pet_matches m
                JOIN pets a ON a.pet_id = m.pet_a_id
                JOIN pets b ON b.pet_id = m.pet_b_id
                WHERE m.deleted_at IS NULL AND m.ended_at"""
                + (active ? " IS NULL" : " IS NOT NULL")
                + " AND a.user_id IN (" + DEMO_USER_IDS_SQL + ")"
                + " AND b.user_id IN (" + DEMO_USER_IDS_SQL + ")";
    }

    private String demoMessageStatusSql(String status) {
        return demoMessageSql("m.status = '" + status + "'");
    }

    private String demoMessageReactionSql() {
        return demoMessageSql("m.reaction_type IS NOT NULL");
    }

    private String demoUnencryptedMessageSql() {
        return demoMessageSql("m.content IS NULL OR m.content NOT LIKE 'enc:v1:%'");
    }

    private String demoMessageSql(String condition) {
        return "SELECT COUNT(*) FROM messages m JOIN chats c ON c.chat_id = m.chat_id"
                + " WHERE m.deleted_at IS NULL AND c.deleted_at IS NULL AND " + condition
                + " AND c.user1_id IN (" + DEMO_USER_IDS_SQL + ")"
                + " AND c.user2_id IN (" + DEMO_USER_IDS_SQL + ")";
    }

    private String demoActivityTypeSql(String type) {
        return "SELECT COUNT(*) FROM activities WHERE deleted_at IS NULL AND type = '" + type
                + "' AND author_id IN (" + DEMO_USER_IDS_SQL + ")";
    }

    private String demoNotificationStatusSql(String status) {
        return "SELECT COUNT(*) FROM notifications WHERE deleted_at IS NULL AND status = '" + status
                + "' AND initiator_id IN (" + DEMO_USER_IDS_SQL + ")"
                + " AND recipient_id IN (" + DEMO_USER_IDS_SQL + ")";
    }

    private void verifyCount(String label, long expected, String sql) {
        long actual = queryCount(sql);
        if (actual != expected) {
            throw new IllegalStateException(
                    "Demo data verification failed for " + label + ": expected " + expected + ", got " + actual);
        }
    }

    private long queryCount(String sql) {
        Long count = jdbcTemplate.queryForObject(sql, Long.class);
        return count == null ? 0 : count;
    }

    private void saveCompletionMarker() {
        ObjectNode counts = JsonNodeFactory.instance.objectNode()
                .put("users", USER_COUNT)
                .put("pets", EXPECTED_PET_COUNT)
                .put("follows", EXPECTED_FOLLOW_COUNT)
                .put("blocks", EXPECTED_BLOCK_COUNT)
                .put("chats", EXPECTED_CHAT_COUNT)
                .put("messages", EXPECTED_MESSAGE_COUNT)
                .put("partnerRequests", EXPECTED_REQUEST_COUNT)
                .put("matches", EXPECTED_MATCH_COUNT)
                .put("activities", EXPECTED_ACTIVITY_COUNT)
                .put("reactions", EXPECTED_REACTION_COUNT)
                .put("notifications", EXPECTED_NOTIFICATION_COUNT);
        ObjectNode value = JsonNodeFactory.instance.objectNode()
                .put("version", 1)
                .set("counts", counts);
        appConfigService.upsertConfig(MARKER_KEY, value, null);
    }

    private static PetPair pair(List<Pet> pets, int fromIndex, int toIndex) {
        return new PetPair(pets.get(fromIndex), pets.get(toIndex));
    }

    private static DemoIdentity identity(
            String displayName,
            String username,
            String emailLocalPart,
            String catName,
            String dogName) {
        return new DemoIdentity(displayName, username, emailLocalPart + DEMO_EMAIL_SUFFIX, catName, dogName);
    }

    private record DemoIdentity(String displayName, String username, String email, String catName, String dogName) {
    }

    private record SeededPets(List<Pet> cats, List<Pet> dogs) {
    }

    private record PetPair(Pet from, Pet to) {
    }

    private record MatchScenario(PetPair pair, UUID matchId, boolean endAfterSharing) {
    }

    private record PartnerData(List<MatchScenario> matches) {
    }

    public record SeedSummary(
            boolean skipped,
            int users,
            int pets,
            int follows,
            int blocks,
            int chats,
            int messages,
            int partnerRequests,
            int matches,
            int activities,
            int reactions,
            int notifications) {

        private static SeedSummary completedResult() {
            return result(false);
        }

        private static SeedSummary skippedResult() {
            return result(true);
        }

        private static SeedSummary result(boolean skipped) {
            return new SeedSummary(
                    skipped,
                    USER_COUNT,
                    EXPECTED_PET_COUNT,
                    EXPECTED_FOLLOW_COUNT,
                    EXPECTED_BLOCK_COUNT,
                    EXPECTED_CHAT_COUNT,
                    EXPECTED_MESSAGE_COUNT,
                    EXPECTED_REQUEST_COUNT,
                    EXPECTED_MATCH_COUNT,
                    EXPECTED_ACTIVITY_COUNT,
                    EXPECTED_REACTION_COUNT,
                    EXPECTED_NOTIFICATION_COUNT);
        }

        public Map<String, Integer> counts() {
            Map<String, Integer> counts = new LinkedHashMap<>();
            counts.put("users", users);
            counts.put("pets", pets);
            counts.put("follows", follows);
            counts.put("blocks", blocks);
            counts.put("chats", chats);
            counts.put("messages", messages);
            counts.put("partnerRequests", partnerRequests);
            counts.put("matches", matches);
            counts.put("activities", activities);
            counts.put("reactions", reactions);
            counts.put("notifications", notifications);
            return counts;
        }
    }
}
