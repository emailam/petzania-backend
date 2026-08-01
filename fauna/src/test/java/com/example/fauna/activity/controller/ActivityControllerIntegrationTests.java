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

import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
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
    void react_whenBlockedByAuthor_forbidden() throws Exception {
        User author = createUser("blkauth");
        User reactor = createUser("blkreac");
        UUID activityId = shareNewPet(author);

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
    }
}
