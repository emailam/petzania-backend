package com.example.fauna.activity.controller;

import com.example.fauna.activity.model.dto.ShareActivityDTO;
import com.example.fauna.activity.model.dto.UpdateActivityReactionDTO;
import com.example.fauna.activity.model.enums.ActivityReactionType;
import com.example.fauna.activity.model.enums.ActivityType;
import com.example.fauna.partner.model.dto.CreatePartnerRequestDTO;
import com.example.fauna.pet.model.entity.Pet;
import com.example.fauna.pet.model.enums.Gender;
import com.example.fauna.pet.model.enums.PetSpecies;
import com.example.fauna.pet.repository.PetRepository;
import com.example.fauna.social.model.entity.Block;
import com.example.fauna.social.model.entity.Follow;
import com.example.fauna.social.repository.BlockRepository;
import com.example.fauna.social.repository.FollowRepository;
import com.example.fauna.support.IntegrationTestBase;
import com.example.fauna.user.model.entity.User;
import com.example.fauna.user.model.misc.UserPrincipal;
import com.example.fauna.user.repository.UserRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.web.servlet.MvcResult;

import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@AutoConfigureMockMvc(addFilters = false)
public class ActivityControllerIntegrationTests extends IntegrationTestBase {

    @Autowired private UserRepository userRepository;
    @Autowired private PetRepository petRepository;
    @Autowired private FollowRepository followRepository;
    @Autowired private BlockRepository blockRepository;

    private User createUser(String name) {
        return userRepository.save(User.builder()
                .username(name)
                .email(name + "@example.com")
                .password("Password123#")
                .name("Test " + name)
                .verified(true)
                .isBlocked(false)
                .latitude(30.0)
                .longitude(31.0)
                .build());
    }

    private Pet createPet(UUID ownerId, Gender gender) {
        return petRepository.save(Pet.builder()
                .name("pet-" + UUID.randomUUID())
                .gender(gender)
                .dateOfBirth(LocalDate.now().minusYears(2))
                .breed("Labrador")
                .species(PetSpecies.DOG)
                .userId(ownerId)
                .build());
    }

    private void authAs(User user) {
        UserPrincipal principal = new UserPrincipal(user);
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(principal, null, principal.getAuthorities()));
    }

    @Test
    void shareNewPet_idempotent_andFeedOnlyFollowing() throws Exception {
        User author = createUser("author");
        User follower = createUser("follow");
        User stranger = createUser("strang");
        Pet subject = createPet(author.getUserId(), Gender.MALE);
        createPet(author.getUserId(), Gender.FEMALE);

        followRepository.save(Follow.builder()
                .followerId(follower.getUserId())
                .followedId(author.getUserId())
                .build());

        authAs(author);
        String body = objectMapper.writeValueAsString(ShareActivityDTO.builder()
                .type(ActivityType.NEW_PET)
                .subjectPetId(subject.getPetId())
                .build());
        String first = mockMvc.perform(post("/api/activities/share")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.type").value("NEW_PET"))
                .andExpect(jsonPath("$.subjectPet.petId").value(subject.getPetId().toString()))
                .andReturn().getResponse().getContentAsString();
        String activityId = objectMapper.readTree(first).get("activityId").asText();

        mockMvc.perform(post("/api/activities/share")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.activityId").value(activityId));

        authAs(follower);
        mockMvc.perform(get("/api/activities/feed"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(1))
                .andExpect(jsonPath("$.content[0].activityId").value(activityId));

        authAs(stranger);
        mockMvc.perform(get("/api/activities/feed"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(0));
    }

    @Test
    void shareMatched_react_andReactorsFollowersFirst() throws Exception {
        User u1 = createUser("owner1");
        User u2 = createUser("owner2");
        User reactorFollowed = createUser("reactf");
        User reactorOther = createUser("reacto");
        Pet p1 = createPet(u1.getUserId(), Gender.MALE);
        Pet p2 = createPet(u2.getUserId(), Gender.FEMALE);

        authAs(u1);
        String req = mockMvc.perform(post("/api/partner/requests")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                new CreatePartnerRequestDTO(p1.getPetId(), p2.getPetId()))))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        UUID requestId = UUID.fromString(objectMapper.readTree(req).get("requestId").asText());

        authAs(u2);
        mockMvc.perform(post("/api/partner/requests/" + requestId + "/accept"))
                .andExpect(status().isOk());

        String matches = mockMvc.perform(get("/api/partner/matches").param("petId", p2.getPetId().toString()))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        UUID matchId = UUID.fromString(objectMapper.readTree(matches).get(0).get("matchId").asText());

        authAs(u1);
        String shared = mockMvc.perform(post("/api/activities/share")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(ShareActivityDTO.builder()
                                .type(ActivityType.MATCHED)
                                .matchId(matchId)
                                .build())))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.subjectPet.petId").value(p1.getPetId().toString()))
                .andExpect(jsonPath("$.partnerPet.petId").value(p2.getPetId().toString()))
                .andReturn().getResponse().getContentAsString();
        UUID activityId = UUID.fromString(objectMapper.readTree(shared).get("activityId").asText());

        followRepository.save(Follow.builder()
                .followerId(u1.getUserId())
                .followedId(reactorFollowed.getUserId())
                .build());

        authAs(reactorOther);
        mockMvc.perform(put("/api/activities/" + activityId + "/reactions")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(UpdateActivityReactionDTO.builder()
                                .reactionType(ActivityReactionType.LIKE)
                                .build())))
                .andExpect(status().isOk());

        authAs(reactorFollowed);
        mockMvc.perform(put("/api/activities/" + activityId + "/reactions")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(UpdateActivityReactionDTO.builder()
                                .reactionType(ActivityReactionType.LOVE)
                                .build())))
                .andExpect(status().isOk());

        authAs(u1);
        mockMvc.perform(get("/api/activities/" + activityId + "/reactions"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[0].userId").value(reactorFollowed.getUserId().toString()))
                .andExpect(jsonPath("$.content[0].followedByViewer").value(true))
                .andExpect(jsonPath("$.content[1].userId").value(reactorOther.getUserId().toString()));
    }

    private UUID createActiveMatch(User ownerA, User ownerB, Pet petA, Pet petB) throws Exception {
        authAs(ownerA);
        String req = mockMvc.perform(post("/api/partner/requests")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                new CreatePartnerRequestDTO(petA.getPetId(), petB.getPetId()))))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        UUID requestId = UUID.fromString(objectMapper.readTree(req).get("requestId").asText());

        authAs(ownerB);
        mockMvc.perform(post("/api/partner/requests/" + requestId + "/accept"))
                .andExpect(status().isOk());

        String matches = mockMvc.perform(get("/api/partner/matches").param("petId", petB.getPetId().toString()))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        return UUID.fromString(objectMapper.readTree(matches).get(0).get("matchId").asText());
    }

    private void endMatch(User actor, UUID matchId) throws Exception {
        authAs(actor);
        mockMvc.perform(post("/api/partner/matches/" + matchId + "/end"))
                .andExpect(status().isOk());
    }

    private void setActivityCreatedAt(UUID activityId, Instant createdAt) {
        jdbcTemplate.update(
                """
                UPDATE activities
                SET created_at = TO_TIMESTAMP(?, 'YYYY-MM-DD"T"HH24:MI:SS"Z"')
                WHERE id = ?
                """,
                createdAt.toString().substring(0, 20),
                activityId);
    }

    @Test
    void shareRelationshipEnded_whenMatchEnded_okAndIdempotent() throws Exception {
        User u1 = createUser("endauth1");
        User u2 = createUser("endauth2");
        Pet p1 = createPet(u1.getUserId(), Gender.MALE);
        Pet p2 = createPet(u2.getUserId(), Gender.FEMALE);
        UUID matchId = createActiveMatch(u1, u2, p1, p2);
        endMatch(u1, matchId);

        authAs(u1);
        String body = objectMapper.writeValueAsString(ShareActivityDTO.builder()
                .type(ActivityType.RELATIONSHIP_ENDED)
                .matchId(matchId)
                .build());
        String first = mockMvc.perform(post("/api/activities/share")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.type").value("RELATIONSHIP_ENDED"))
                .andExpect(jsonPath("$.subjectPet.petId").value(p1.getPetId().toString()))
                .andExpect(jsonPath("$.partnerPet.petId").value(p2.getPetId().toString()))
                .andReturn().getResponse().getContentAsString();
        String activityId = objectMapper.readTree(first).get("activityId").asText();

        mockMvc.perform(post("/api/activities/share")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.activityId").value(activityId));
    }

    @Test
    void shareMatched_whenMatchEnded_badRequest() throws Exception {
        User u1 = createUser("matend1");
        User u2 = createUser("matend2");
        Pet p1 = createPet(u1.getUserId(), Gender.MALE);
        Pet p2 = createPet(u2.getUserId(), Gender.FEMALE);
        UUID matchId = createActiveMatch(u1, u2, p1, p2);
        endMatch(u1, matchId);

        authAs(u1);
        mockMvc.perform(post("/api/activities/share")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(ShareActivityDTO.builder()
                                .type(ActivityType.MATCHED)
                                .matchId(matchId)
                                .build())))
                .andExpect(status().isBadRequest());
    }

    @Test
    void shareRelationshipEnded_whenMatchStillActive_badRequest() throws Exception {
        User u1 = createUser("endact1");
        User u2 = createUser("endact2");
        Pet p1 = createPet(u1.getUserId(), Gender.MALE);
        Pet p2 = createPet(u2.getUserId(), Gender.FEMALE);
        UUID matchId = createActiveMatch(u1, u2, p1, p2);

        authAs(u1);
        mockMvc.perform(post("/api/activities/share")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(ShareActivityDTO.builder()
                                .type(ActivityType.RELATIONSHIP_ENDED)
                                .matchId(matchId)
                                .build())))
                .andExpect(status().isBadRequest());
    }

    @Test
    void shareMatched_byNonOwner_forbidden() throws Exception {
        User u1 = createUser("matown1");
        User u2 = createUser("matown2");
        User stranger = createUser("matstrang");
        Pet p1 = createPet(u1.getUserId(), Gender.MALE);
        Pet p2 = createPet(u2.getUserId(), Gender.FEMALE);
        UUID matchId = createActiveMatch(u1, u2, p1, p2);

        authAs(stranger);
        mockMvc.perform(post("/api/activities/share")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(ShareActivityDTO.builder()
                                .type(ActivityType.MATCHED)
                                .matchId(matchId)
                                .build())))
                .andExpect(status().isForbidden());
    }

    @Test
    void shareNewPet_byNonOwner_forbidden() throws Exception {
        User owner = createUser("petown");
        User other = createUser("petoth");
        Pet pet = createPet(owner.getUserId(), Gender.MALE);

        authAs(other);
        mockMvc.perform(post("/api/activities/share")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(ShareActivityDTO.builder()
                                .type(ActivityType.NEW_PET)
                                .subjectPetId(pet.getPetId())
                                .build())))
                .andExpect(status().isForbidden());
    }

    @Test
    void shareMatched_missingMatchId_badRequest() throws Exception {
        User user = createUser("missmatch");
        authAs(user);
        mockMvc.perform(post("/api/activities/share")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(ShareActivityDTO.builder()
                                .type(ActivityType.MATCHED)
                                .build())))
                .andExpect(status().isBadRequest());
    }

    @Test
    void shareNewPet_missingSubjectPetId_badRequest() throws Exception {
        User user = createUser("misspet");
        authAs(user);
        mockMvc.perform(post("/api/activities/share")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(ShareActivityDTO.builder()
                                .type(ActivityType.NEW_PET)
                                .build())))
                .andExpect(status().isBadRequest());
    }

    @Test
    void getFeed_ordersByCreatedAtDescAndPaginates() throws Exception {
        User author = createUser("feedauth");
        User follower = createUser("feedfol");
        followRepository.save(Follow.builder()
                .followerId(follower.getUserId())
                .followedId(author.getUserId())
                .build());

        UUID oldest = shareNewPet(author);
        UUID middle = shareNewPet(author);
        UUID newest = shareNewPet(author);

        setActivityCreatedAt(oldest, Instant.parse("2024-03-01T10:00:00Z"));
        setActivityCreatedAt(middle, Instant.parse("2024-03-01T11:00:00Z"));
        setActivityCreatedAt(newest, Instant.parse("2024-03-01T12:00:00Z"));

        authAs(follower);
        mockMvc.perform(get("/api/activities/feed").param("page", "0").param("size", "2"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(3))
                .andExpect(jsonPath("$.content.length()").value(2))
                .andExpect(jsonPath("$.content[0].activityId").value(newest.toString()))
                .andExpect(jsonPath("$.content[1].activityId").value(middle.toString()));

        mockMvc.perform(get("/api/activities/feed").param("page", "1").param("size", "2"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(3))
                .andExpect(jsonPath("$.content.length()").value(1))
                .andExpect(jsonPath("$.content[0].activityId").value(oldest.toString()));
    }

    @Test
    void getMyActivities_returnsOnlyCurrentUsersActivitiesNewestFirst() throws Exception {
        User owner = createUser("myactown");
        User other = createUser("myactoth");

        UUID older = shareNewPet(owner);
        UUID newer = shareNewPet(owner);
        shareNewPet(other);
        setActivityCreatedAt(older, Instant.parse("2024-04-01T10:00:00Z"));
        setActivityCreatedAt(newer, Instant.parse("2024-04-01T12:00:00Z"));
        reactAs(owner, newer, ActivityReactionType.LOVE);

        authAs(owner);
        mockMvc.perform(get("/api/activities/my-activities"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(2))
                .andExpect(jsonPath("$.content.length()").value(2))
                .andExpect(jsonPath("$.content[0].activityId").value(newer.toString()))
                .andExpect(jsonPath("$.content[1].activityId").value(older.toString()))
                .andExpect(jsonPath("$.content[0].author.userId").value(owner.getUserId().toString()))
                .andExpect(jsonPath("$.content[0].viewerReaction").value("LOVE"))
                .andExpect(jsonPath("$.content[0].reactionCounts.LOVE").value(1));
    }

    @Test
    void getMyActivities_paginatesAndExcludesDeletedActivities() throws Exception {
        User owner = createUser("myactpage");
        UUID oldest = shareNewPet(owner);
        UUID middle = shareNewPet(owner);
        UUID newest = shareNewPet(owner);
        setActivityCreatedAt(oldest, Instant.parse("2024-05-01T10:00:00Z"));
        setActivityCreatedAt(middle, Instant.parse("2024-05-01T11:00:00Z"));
        setActivityCreatedAt(newest, Instant.parse("2024-05-01T12:00:00Z"));

        authAs(owner);
        mockMvc.perform(delete("/api/activities/" + middle))
                .andExpect(status().isNoContent());

        mockMvc.perform(get("/api/activities/my-activities").param("page", "0").param("size", "1"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(2))
                .andExpect(jsonPath("$.totalPages").value(2))
                .andExpect(jsonPath("$.content[0].activityId").value(newest.toString()));

        mockMvc.perform(get("/api/activities/my-activities").param("page", "1").param("size", "1"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[0].activityId").value(oldest.toString()));
    }

    @Test
    void getMyActivities_emptyPageAndInvalidSize() throws Exception {
        User owner = createUser("myactempty");
        authAs(owner);

        mockMvc.perform(get("/api/activities/my-activities"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(0))
                .andExpect(jsonPath("$.content.length()").value(0));

        mockMvc.perform(get("/api/activities/my-activities").param("size", "0"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void deleteActivity_unknown_notFound() throws Exception {
        User user = createUser("delmiss");
        authAs(user);
        mockMvc.perform(delete("/api/activities/" + UUID.randomUUID()))
                .andExpect(status().isNotFound());
    }

    @Test
    void removeReaction_whenNone_notFound() throws Exception {
        User author = createUser("nrmauth");
        User other = createUser("nrmoth");
        UUID activityId = shareNewPet(author);
        authAs(other);
        mockMvc.perform(delete("/api/activities/" + activityId + "/reactions"))
                .andExpect(status().isNotFound());
    }

    @Test
    void removeReaction_unknownActivity_notFound() throws Exception {
        User user = createUser("nrmmiss");
        authAs(user);
        mockMvc.perform(delete("/api/activities/" + UUID.randomUUID() + "/reactions"))
                .andExpect(status().isNotFound());
    }

    private UUID shareNewPet(User author) throws Exception {
        Pet subject = createPet(author.getUserId(), Gender.MALE);
        authAs(author);
        String shared = mockMvc.perform(post("/api/activities/share")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(ShareActivityDTO.builder()
                                .type(ActivityType.NEW_PET)
                                .subjectPetId(subject.getPetId())
                                .build())))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        return UUID.fromString(objectMapper.readTree(shared).get("activityId").asText());
    }

    private String reactionBody(ActivityReactionType type) throws Exception {
        return objectMapper.writeValueAsString(UpdateActivityReactionDTO.builder()
                .reactionType(type)
                .build());
    }

    private void reactAs(User user, UUID activityId, ActivityReactionType type) throws Exception {
        authAs(user);
        mockMvc.perform(put("/api/activities/" + activityId + "/reactions")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(reactionBody(type)))
                .andExpect(status().isOk());
    }

    private void setReactionCreatedAt(UUID activityId, UUID userId, Instant createdAt) {
        // Write wall-clock UTC into TIMESTAMP so Hibernate reads the same Instant back.
        jdbcTemplate.update(
                """
                UPDATE activity_reactions
                SET created_at = TO_TIMESTAMP(?, 'YYYY-MM-DD"T"HH24:MI:SS"Z"')
                WHERE activity_id = ? AND user_id = ? AND deleted_at IS NULL
                """,
                createdAt.toString().substring(0, 20), // 2024-01-01T11:00:00Z
                activityId,
                userId);
    }

    @Test
    void getReactors_ordersFollowedFirstThenNewest() throws Exception {
        User author = createUser("ordauth");
        User viewer = createUser("ordview");
        User followedOlder = createUser("ordfolold");
        User followedNewer = createUser("ordfolnew");
        User stranger = createUser("ordstrang");
        UUID activityId = shareNewPet(author);

        followRepository.save(Follow.builder()
                .followerId(viewer.getUserId())
                .followedId(followedOlder.getUserId())
                .build());
        followRepository.save(Follow.builder()
                .followerId(viewer.getUserId())
                .followedId(followedNewer.getUserId())
                .build());

        reactAs(followedOlder, activityId, ActivityReactionType.LIKE);
        reactAs(stranger, activityId, ActivityReactionType.LOVE);
        reactAs(followedNewer, activityId, ActivityReactionType.HAHA);

        Instant t0 = Instant.parse("2024-01-01T10:00:00Z");
        Instant t1 = Instant.parse("2024-01-01T11:00:00Z");
        Instant t2 = Instant.parse("2024-01-01T12:00:00Z");
        setReactionCreatedAt(activityId, followedOlder.getUserId(), t0);
        setReactionCreatedAt(activityId, stranger.getUserId(), t2);
        setReactionCreatedAt(activityId, followedNewer.getUserId(), t1);

        authAs(viewer);
        mockMvc.perform(get("/api/activities/" + activityId + "/reactions"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(3))
                .andExpect(jsonPath("$.content[0].userId").value(followedNewer.getUserId().toString()))
                .andExpect(jsonPath("$.content[0].username").value("ordfolnew"))
                .andExpect(jsonPath("$.content[0].reactionType").value("HAHA"))
                .andExpect(jsonPath("$.content[0].followedByViewer").value(true))
                .andExpect(jsonPath("$.content[0].createdAt").value("2024-01-01T11:00:00Z"))
                .andExpect(jsonPath("$.content[1].userId").value(followedOlder.getUserId().toString()))
                .andExpect(jsonPath("$.content[1].followedByViewer").value(true))
                .andExpect(jsonPath("$.content[1].reactionType").value("LIKE"))
                .andExpect(jsonPath("$.content[2].userId").value(stranger.getUserId().toString()))
                .andExpect(jsonPath("$.content[2].username").value("ordstrang"))
                .andExpect(jsonPath("$.content[2].followedByViewer").value(false))
                .andExpect(jsonPath("$.content[2].reactionType").value("LOVE"));
    }

    @Test
    void getReactors_hidesBlockedReactorsEitherWay() throws Exception {
        User author = createUser("hidauth");
        User viewer = createUser("hidview");
        User visible = createUser("hidvis");
        User blockedByViewer = createUser("hidblkout");
        User blockedViewer = createUser("hidblkin");
        UUID activityId = shareNewPet(author);

        reactAs(visible, activityId, ActivityReactionType.LIKE);
        reactAs(blockedByViewer, activityId, ActivityReactionType.LOVE);
        reactAs(blockedViewer, activityId, ActivityReactionType.HAHA);

        blockRepository.save(Block.builder()
                .blockerId(viewer.getUserId())
                .blockedId(blockedByViewer.getUserId())
                .createdAt(Instant.now())
                .build());
        blockRepository.save(Block.builder()
                .blockerId(blockedViewer.getUserId())
                .blockedId(viewer.getUserId())
                .createdAt(Instant.now())
                .build());

        authAs(viewer);
        mockMvc.perform(get("/api/activities/" + activityId + "/reactions"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(1))
                .andExpect(jsonPath("$.content.length()").value(1))
                .andExpect(jsonPath("$.content[0].userId").value(visible.getUserId().toString()))
                .andExpect(jsonPath("$.content[0].username").value("hidvis"))
                .andExpect(jsonPath("$.content[0].reactionType").value("LIKE"));
    }

    @Test
    void getReactors_excludesSoftDeletedReactions() throws Exception {
        User author = createUser("sofauth");
        User kept = createUser("sofkept");
        User removed = createUser("sofrmvd");
        UUID activityId = shareNewPet(author);

        reactAs(kept, activityId, ActivityReactionType.LIKE);
        reactAs(removed, activityId, ActivityReactionType.LOVE);

        authAs(removed);
        mockMvc.perform(delete("/api/activities/" + activityId + "/reactions"))
                .andExpect(status().isNoContent());

        authAs(author);
        mockMvc.perform(get("/api/activities/" + activityId + "/reactions"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(1))
                .andExpect(jsonPath("$.content.length()").value(1))
                .andExpect(jsonPath("$.content[0].userId").value(kept.getUserId().toString()))
                .andExpect(jsonPath("$.content[0].reactionType").value("LIKE"));
    }

    @Test
    void getReactors_paginatesFilteredSet() throws Exception {
        User author = createUser("pagauth");
        User viewer = createUser("pagview");
        User r1 = createUser("pagr1");
        User r2 = createUser("pagr2");
        User r3 = createUser("pagr3");
        User blocked = createUser("pagblk");
        UUID activityId = shareNewPet(author);

        reactAs(r1, activityId, ActivityReactionType.LIKE);
        reactAs(r2, activityId, ActivityReactionType.LOVE);
        reactAs(r3, activityId, ActivityReactionType.HAHA);
        reactAs(blocked, activityId, ActivityReactionType.SAD);

        Instant t1 = Instant.parse("2024-02-01T10:00:00Z");
        Instant t2 = Instant.parse("2024-02-01T11:00:00Z");
        Instant t3 = Instant.parse("2024-02-01T12:00:00Z");
        Instant tBlocked = Instant.parse("2024-02-01T13:00:00Z");
        setReactionCreatedAt(activityId, r1.getUserId(), t1);
        setReactionCreatedAt(activityId, r2.getUserId(), t2);
        setReactionCreatedAt(activityId, r3.getUserId(), t3);
        setReactionCreatedAt(activityId, blocked.getUserId(), tBlocked);

        blockRepository.save(Block.builder()
                .blockerId(viewer.getUserId())
                .blockedId(blocked.getUserId())
                .createdAt(Instant.now())
                .build());

        authAs(viewer);
        mockMvc.perform(get("/api/activities/" + activityId + "/reactions")
                        .param("page", "0")
                        .param("size", "2"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(3))
                .andExpect(jsonPath("$.content.length()").value(2))
                .andExpect(jsonPath("$.content[0].userId").value(r3.getUserId().toString()))
                .andExpect(jsonPath("$.content[1].userId").value(r2.getUserId().toString()));

        mockMvc.perform(get("/api/activities/" + activityId + "/reactions")
                        .param("page", "1")
                        .param("size", "2"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(3))
                .andExpect(jsonPath("$.content.length()").value(1))
                .andExpect(jsonPath("$.content[0].userId").value(r1.getUserId().toString()));
    }

    @Test
    void getReactors_unknownActivity_notFound() throws Exception {
        User user = createUser("misslist");
        authAs(user);
        mockMvc.perform(get("/api/activities/" + UUID.randomUUID() + "/reactions"))
                .andExpect(status().isNotFound());
    }

    @Test
    void reactionCounts_allTypesZeroOnFreshShare() throws Exception {
        User author = createUser("zeroauth");
        Pet subject = createPet(author.getUserId(), Gender.MALE);
        authAs(author);
        mockMvc.perform(post("/api/activities/share")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(ShareActivityDTO.builder()
                                .type(ActivityType.NEW_PET)
                                .subjectPetId(subject.getPetId())
                                .build())))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.reactionCounts.LIKE").value(0))
                .andExpect(jsonPath("$.reactionCounts.LOVE").value(0))
                .andExpect(jsonPath("$.reactionCounts.HAHA").value(0))
                .andExpect(jsonPath("$.reactionCounts.SAD").value(0))
                .andExpect(jsonPath("$.reactionCounts.ANGRY").value(0));
    }

    @Test
    void reactionCounts_aggregatesMultipleReactorsAndTypes() throws Exception {
        User author = createUser("aggauth");
        User like1 = createUser("agglike1");
        User like2 = createUser("agglike2");
        User love = createUser("agglove");
        UUID activityId = shareNewPet(author);

        reactAs(like1, activityId, ActivityReactionType.LIKE);
        reactAs(like2, activityId, ActivityReactionType.LIKE);
        authAs(love);
        mockMvc.perform(put("/api/activities/" + activityId + "/reactions")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(reactionBody(ActivityReactionType.LOVE)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.reactionCounts.LIKE").value(2))
                .andExpect(jsonPath("$.reactionCounts.LOVE").value(1))
                .andExpect(jsonPath("$.reactionCounts.HAHA").value(0))
                .andExpect(jsonPath("$.reactionCounts.SAD").value(0))
                .andExpect(jsonPath("$.reactionCounts.ANGRY").value(0));
    }

    @Test
    void reactionCounts_decrementsOnRemove() throws Exception {
        User author = createUser("decauth");
        User a = createUser("decreaca");
        User b = createUser("decreacb");
        UUID activityId = shareNewPet(author);

        reactAs(a, activityId, ActivityReactionType.LIKE);
        authAs(b);
        mockMvc.perform(put("/api/activities/" + activityId + "/reactions")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(reactionBody(ActivityReactionType.LIKE)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.reactionCounts.LIKE").value(2));

        authAs(a);
        mockMvc.perform(delete("/api/activities/" + activityId + "/reactions"))
                .andExpect(status().isNoContent());

        authAs(b);
        mockMvc.perform(put("/api/activities/" + activityId + "/reactions")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(reactionBody(ActivityReactionType.LIKE)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.reactionCounts.LIKE").value(1))
                .andExpect(jsonPath("$.reactionCounts.LOVE").value(0));
    }

    @Test
    void reactionCounts_ignoresSoftDeletedReaction() throws Exception {
        User author = createUser("ignauth");
        User a = createUser("ignsofta");
        User b = createUser("ignsoftb");
        UUID activityId = shareNewPet(author);

        reactAs(a, activityId, ActivityReactionType.LIKE);
        reactAs(b, activityId, ActivityReactionType.LOVE);

        authAs(a);
        mockMvc.perform(delete("/api/activities/" + activityId + "/reactions"))
                .andExpect(status().isNoContent());

        authAs(b);
        mockMvc.perform(put("/api/activities/" + activityId + "/reactions")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(reactionBody(ActivityReactionType.LOVE)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.reactionCounts.LIKE").value(0))
                .andExpect(jsonPath("$.reactionCounts.LOVE").value(1));
    }

    @Test
    void react_changesType_keepsSingleRowAndUpdatesCounts() throws Exception {
        User author = createUser("chgauth");
        User reactor = createUser("chgreac");
        UUID activityId = shareNewPet(author);

        authAs(reactor);
        mockMvc.perform(put("/api/activities/" + activityId + "/reactions")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(reactionBody(ActivityReactionType.LIKE)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.viewerReaction").value("LIKE"))
                .andExpect(jsonPath("$.reactionCounts.LIKE").value(1))
                .andExpect(jsonPath("$.reactionCounts.LOVE").value(0));

        mockMvc.perform(put("/api/activities/" + activityId + "/reactions")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(reactionBody(ActivityReactionType.LOVE)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.viewerReaction").value("LOVE"))
                .andExpect(jsonPath("$.reactionCounts.LIKE").value(0))
                .andExpect(jsonPath("$.reactionCounts.LOVE").value(1));

        Integer rows = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM activity_reactions WHERE activity_id = ? AND user_id = ?",
                Integer.class,
                activityId,
                reactor.getUserId());
        assertEquals(1, rows);
    }

    @Test
    void react_afterRemove_restoresSameRow() throws Exception {
        User author = createUser("rstauth");
        User reactor = createUser("rstreac");
        UUID activityId = shareNewPet(author);

        authAs(reactor);
        mockMvc.perform(put("/api/activities/" + activityId + "/reactions")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(reactionBody(ActivityReactionType.LIKE)))
                .andExpect(status().isOk());

        UUID reactionId = jdbcTemplate.queryForObject(
                "SELECT id FROM activity_reactions WHERE activity_id = ? AND user_id = ? AND deleted_at IS NULL",
                UUID.class,
                activityId,
                reactor.getUserId());

        mockMvc.perform(delete("/api/activities/" + activityId + "/reactions"))
                .andExpect(status().isNoContent());

        assertEquals(1, jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM activity_reactions WHERE id = ? AND deleted_at IS NOT NULL",
                Integer.class,
                reactionId));

        mockMvc.perform(put("/api/activities/" + activityId + "/reactions")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(reactionBody(ActivityReactionType.HAHA)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.viewerReaction").value("HAHA"))
                .andExpect(jsonPath("$.reactionCounts.HAHA").value(1))
                .andExpect(jsonPath("$.reactionCounts.LIKE").value(0));

        assertEquals(1, jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM activity_reactions WHERE activity_id = ? AND user_id = ?",
                Integer.class,
                activityId,
                reactor.getUserId()));
        assertEquals(reactionId, jdbcTemplate.queryForObject(
                "SELECT id FROM activity_reactions WHERE activity_id = ? AND user_id = ? AND deleted_at IS NULL",
                UUID.class,
                activityId,
                reactor.getUserId()));
    }

    @Test
    void react_unknownActivity_notFound() throws Exception {
        User user = createUser("missreac");
        authAs(user);
        mockMvc.perform(put("/api/activities/" + UUID.randomUUID() + "/reactions")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(reactionBody(ActivityReactionType.LIKE)))
                .andExpect(status().isNotFound());
    }

    @Test
    void deleteActivity_byNonAuthor_forbidden() throws Exception {
        User author = createUser("delauth");
        User other = createUser("deloth");
        UUID activityId = shareNewPet(author);

        authAs(other);
        mockMvc.perform(delete("/api/activities/" + activityId))
                .andExpect(status().isForbidden());
    }

    @Test
    void deleteActivity_byAuthor_removesFromFollowerFeed() throws Exception {
        User author = createUser("delauth2");
        User follower = createUser("delfol2");
        followRepository.save(Follow.builder()
                .followerId(follower.getUserId())
                .followedId(author.getUserId())
                .build());
        UUID activityId = shareNewPet(author);

        authAs(author);
        mockMvc.perform(delete("/api/activities/" + activityId))
                .andExpect(status().isNoContent());

        authAs(follower);
        mockMvc.perform(get("/api/activities/feed"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(0));
    }

    @Test
    void deleteActivity_byAuthor_softDeletesReactions() throws Exception {
        User author = createUser("delauth3");
        User reactor = createUser("delreac3");
        UUID activityId = shareNewPet(author);

        authAs(reactor);
        mockMvc.perform(put("/api/activities/" + activityId + "/reactions")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(UpdateActivityReactionDTO.builder()
                                .reactionType(ActivityReactionType.LOVE)
                                .build())))
                .andExpect(status().isOk());

        authAs(author);
        mockMvc.perform(delete("/api/activities/" + activityId))
                .andExpect(status().isNoContent());

        Integer softDeleted = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM activity_reactions WHERE activity_id = ? AND deleted_at IS NOT NULL",
                Integer.class,
                activityId);
        Integer stillActive = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM activity_reactions WHERE activity_id = ? AND deleted_at IS NULL",
                Integer.class,
                activityId);
        assertEquals(1, softDeleted);
        assertEquals(0, stillActive);
    }

    @Test
    void blockFollowedAuthor_removesFollowAndDropsTheirActivityFromFeed() throws Exception {
        User author = createUser("blkfeedauth");
        User viewer = createUser("blkfeedview");
        followRepository.save(Follow.builder()
                .followerId(viewer.getUserId())
                .followedId(author.getUserId())
                .build());
        UUID activityId = shareNewPet(author);

        authAs(viewer);
        mockMvc.perform(get("/api/activities/feed"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(1))
                .andExpect(jsonPath("$.content[0].activityId").value(activityId.toString()));

        mockMvc.perform(post("/api/friends/block/" + author.getUserId()))
                .andExpect(status().isCreated());

        assertFalse(followRepository.existsByFollowerIdAndFollowedId(viewer.getUserId(), author.getUserId()));

        mockMvc.perform(get("/api/activities/feed"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(0));
    }

    @Test
    void whenBlockedByAuthor_forbidsReactRemoveAndListReactors() throws Exception {
        User author = createUser("blkauth");
        User reactor = createUser("blkreac");
        UUID activityId = shareNewPet(author);

        authAs(reactor);
        mockMvc.perform(put("/api/activities/" + activityId + "/reactions")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(UpdateActivityReactionDTO.builder()
                                .reactionType(ActivityReactionType.LOVE)
                                .build())))
                .andExpect(status().isOk());

        blockRepository.save(Block.builder()
                .blockerId(author.getUserId())
                .blockedId(reactor.getUserId())
                .createdAt(Instant.now())
                .build());

        authAs(reactor);
        mockMvc.perform(put("/api/activities/" + activityId + "/reactions")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(UpdateActivityReactionDTO.builder()
                                .reactionType(ActivityReactionType.LIKE)
                                .build())))
                .andExpect(status().isForbidden());
        mockMvc.perform(delete("/api/activities/" + activityId + "/reactions"))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/api/activities/" + activityId + "/reactions"))
                .andExpect(status().isForbidden());
    }

    @Test
    void whenReactorBlockedAuthor_reactForbidden() throws Exception {
        User author = createUser("blkauth2");
        User reactor = createUser("blkreac2");
        UUID activityId = shareNewPet(author);

        blockRepository.save(Block.builder()
                .blockerId(reactor.getUserId())
                .blockedId(author.getUserId())
                .createdAt(Instant.now())
                .build());

        authAs(reactor);
        mockMvc.perform(put("/api/activities/" + activityId + "/reactions")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(UpdateActivityReactionDTO.builder()
                                .reactionType(ActivityReactionType.LIKE)
                                .build())))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/api/activities/" + activityId + "/reactions"))
                .andExpect(status().isForbidden());
    }

    @Test
    void shareMatched_unknownMatchId_badRequest() throws Exception {
        User user = createUser("unkmatch");
        authAs(user);
        mockMvc.perform(post("/api/activities/share")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(ShareActivityDTO.builder()
                                .type(ActivityType.MATCHED)
                                .matchId(UUID.randomUUID())
                                .build())))
                .andExpect(status().isBadRequest());
    }

    @Test
    void share_missingType_notAcceptable() throws Exception {
        User user = createUser("misstype");
        authAs(user);
        mockMvc.perform(post("/api/activities/share")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"subjectPetId\":\"" + UUID.randomUUID() + "\"}"))
                .andExpect(status().isNotAcceptable());
    }

    @Test
    void shareNewPet_afterDelete_createsNewActivity() throws Exception {
        User author = createUser("reshareauth");
        Pet subject = createPet(author.getUserId(), Gender.MALE);
        authAs(author);
        String body = objectMapper.writeValueAsString(ShareActivityDTO.builder()
                .type(ActivityType.NEW_PET)
                .subjectPetId(subject.getPetId())
                .build());
        String first = mockMvc.perform(post("/api/activities/share")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        UUID firstId = UUID.fromString(objectMapper.readTree(first).get("activityId").asText());

        mockMvc.perform(delete("/api/activities/" + firstId))
                .andExpect(status().isNoContent());

        String second = mockMvc.perform(post("/api/activities/share")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.type").value("NEW_PET"))
                .andExpect(jsonPath("$.subjectPet.petId").value(subject.getPetId().toString()))
                .andReturn().getResponse().getContentAsString();
        UUID secondId = UUID.fromString(objectMapper.readTree(second).get("activityId").asText());
        assertFalse(firstId.equals(secondId));
    }

    @Test
    void reactAndListReactors_afterActivityDeleted_notFound() throws Exception {
        User author = createUser("goneauth");
        User reactor = createUser("gonereac");
        UUID activityId = shareNewPet(author);

        authAs(author);
        mockMvc.perform(delete("/api/activities/" + activityId))
                .andExpect(status().isNoContent());

        authAs(reactor);
        mockMvc.perform(put("/api/activities/" + activityId + "/reactions")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(reactionBody(ActivityReactionType.LIKE)))
                .andExpect(status().isNotFound());
        mockMvc.perform(get("/api/activities/" + activityId + "/reactions"))
                .andExpect(status().isNotFound());
        mockMvc.perform(delete("/api/activities/" + activityId + "/reactions"))
                .andExpect(status().isNotFound());
    }

    @Test
    void getReactors_excludesSoftDeletedReactorUser() throws Exception {
        User author = createUser("deluauth");
        User kept = createUser("delukept");
        User deleted = createUser("delugone");
        UUID activityId = shareNewPet(author);

        reactAs(kept, activityId, ActivityReactionType.LIKE);
        reactAs(deleted, activityId, ActivityReactionType.LOVE);

        jdbcTemplate.update("UPDATE users SET deleted_at = now() WHERE user_id = ?", deleted.getUserId());

        authAs(author);
        mockMvc.perform(get("/api/activities/" + activityId + "/reactions"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(1))
                .andExpect(jsonPath("$.content.length()").value(1))
                .andExpect(jsonPath("$.content[0].userId").value(kept.getUserId().toString()));
    }

    @Test
    void shareNewPet_concurrentDoubleShare_oneRow() throws Exception {
        User author = createUser("concshr");
        Pet subject = createPet(author.getUserId(), Gender.MALE);
        String body = objectMapper.writeValueAsString(ShareActivityDTO.builder()
                .type(ActivityType.NEW_PET)
                .subjectPetId(subject.getPetId())
                .build());

        CountDownLatch start = new CountDownLatch(1);
        CountDownLatch done = new CountDownLatch(2);
        AtomicInteger created = new AtomicInteger();

        Runnable task = () -> {
            try {
                start.await(30, TimeUnit.SECONDS);
                authAs(author);
                MvcResult result = mockMvc.perform(post("/api/activities/share")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(body))
                        .andReturn();
                if (result.getResponse().getStatus() == 201) {
                    created.incrementAndGet();
                }
            } catch (Exception ignored) {
                // uniqueness race may surface as exception; DB assert is source of truth
            } finally {
                done.countDown();
            }
        };

        Thread t1 = new Thread(task);
        Thread t2 = new Thread(task);
        t1.start();
        t2.start();
        start.countDown();
        assertTrue(done.await(30, TimeUnit.SECONDS));

        Integer rows = jdbcTemplate.queryForObject(
                """
                SELECT COUNT(*) FROM activities
                WHERE author_id = ? AND type = 'NEW_PET' AND subject_pet_id = ? AND deleted_at IS NULL
                """,
                Integer.class,
                author.getUserId(),
                subject.getPetId());
        assertEquals(1, rows);
        assertTrue(created.get() >= 1);
    }

    @Test
    void react_concurrentDoubleFirstReact_oneRow() throws Exception {
        User author = createUser("concrct");
        User reactor = createUser("concreac");
        UUID activityId = shareNewPet(author);
        String body = reactionBody(ActivityReactionType.LIKE);

        CountDownLatch start = new CountDownLatch(1);
        CountDownLatch done = new CountDownLatch(2);
        AtomicInteger ok = new AtomicInteger();

        Runnable task = () -> {
            try {
                start.await(30, TimeUnit.SECONDS);
                authAs(reactor);
                MvcResult result = mockMvc.perform(put("/api/activities/" + activityId + "/reactions")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(body))
                        .andReturn();
                if (result.getResponse().getStatus() == 200) {
                    ok.incrementAndGet();
                }
            } catch (Exception ignored) {
                // uniqueness race may surface as exception; DB assert is source of truth
            } finally {
                done.countDown();
            }
        };

        Thread t1 = new Thread(task);
        Thread t2 = new Thread(task);
        t1.start();
        t2.start();
        start.countDown();
        assertTrue(done.await(30, TimeUnit.SECONDS));

        Integer rows = jdbcTemplate.queryForObject(
                """
                SELECT COUNT(*) FROM activity_reactions
                WHERE activity_id = ? AND user_id = ? AND deleted_at IS NULL
                """,
                Integer.class,
                activityId,
                reactor.getUserId());
        assertEquals(1, rows);
        assertTrue(ok.get() >= 1);
    }

    @Test
    void getFeed_sizeZeroOrNegative_badRequest() throws Exception {
        User viewer = createUser("pgfeed0");
        authAs(viewer);

        mockMvc.perform(get("/api/activities/feed").param("page", "0").param("size", "0"))
                .andExpect(status().isBadRequest());
        mockMvc.perform(get("/api/activities/feed").param("page", "0").param("size", "-1"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void getReactors_sizeZero_badRequest() throws Exception {
        User author = createUser("pgreact");
        UUID activityId = shareNewPet(author);
        authAs(author);

        mockMvc.perform(get("/api/activities/" + activityId + "/reactions")
                        .param("page", "0")
                        .param("size", "0"))
                .andExpect(status().isBadRequest());
        mockMvc.perform(get("/api/activities/" + activityId + "/reactions")
                        .param("page", "0")
                        .param("size", "-1"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void getFeed_largeSize_returnsOk() throws Exception {
        User author = createUser("pglarge");
        User follower = createUser("pgfolow");
        followRepository.save(Follow.builder()
                .followerId(follower.getUserId())
                .followedId(author.getUserId())
                .build());
        shareNewPet(author);
        shareNewPet(author);
        shareNewPet(author);

        authAs(follower);
        String feed = mockMvc.perform(get("/api/activities/feed").param("page", "0").param("size", "100"))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        assertTrue(objectMapper.readTree(feed).get("content").size() <= 100);
    }

    @Test
    void shareNewPet_setsCreatedAtNearNow() throws Exception {
        User author = createUser("timeauth");
        Pet subject = createPet(author.getUserId(), Gender.MALE);
        Instant before = Instant.now().minusSeconds(5);

        authAs(author);
        String shared = mockMvc.perform(post("/api/activities/share")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(ShareActivityDTO.builder()
                                .type(ActivityType.NEW_PET)
                                .subjectPetId(subject.getPetId())
                                .build())))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.createdAt").exists())
                .andReturn().getResponse().getContentAsString();

        Instant createdAt = Instant.parse(objectMapper.readTree(shared).get("createdAt").asText());
        Instant after = Instant.now().plusSeconds(5);
        assertFalse(createdAt.isBefore(before));
        assertFalse(createdAt.isAfter(after));
        assertTrue(Duration.between(createdAt, Instant.now()).abs().getSeconds() < 5);
    }

    @Test
    void react_setsReactionCreatedAtNearNow() throws Exception {
        User author = createUser("timerect");
        User reactor = createUser("timereac");
        UUID activityId = shareNewPet(author);
        Instant before = Instant.now().minusSeconds(5);

        reactAs(reactor, activityId, ActivityReactionType.LIKE);

        authAs(author);
        String reactors = mockMvc.perform(get("/api/activities/" + activityId + "/reactions"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[0].createdAt").exists())
                .andReturn().getResponse().getContentAsString();

        Instant createdAt = Instant.parse(
                objectMapper.readTree(reactors).get("content").get(0).get("createdAt").asText());
        Instant after = Instant.now().plusSeconds(5);
        assertFalse(createdAt.isBefore(before));
        assertFalse(createdAt.isAfter(after));
        assertTrue(Duration.between(createdAt, Instant.now()).abs().getSeconds() < 5);
    }
}
