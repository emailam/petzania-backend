package com.example.fauna.social.controller;

import com.example.fauna.activity.model.dto.UpdateActivityReactionDTO;
import com.example.fauna.activity.model.entity.Activity;
import com.example.fauna.activity.model.entity.ActivityReaction;
import com.example.fauna.activity.model.enums.ActivityReactionType;
import com.example.fauna.activity.model.enums.ActivityType;
import com.example.fauna.activity.repository.ActivityReactionRepository;
import com.example.fauna.activity.repository.ActivityRepository;
import com.example.fauna.chat.model.dto.SendMessageDTO;
import com.example.fauna.chat.model.dto.UpdateMessageContentDTO;
import com.example.fauna.chat.model.dto.UpdateMessageReactDTO;
import com.example.fauna.chat.model.entity.Chat;
import com.example.fauna.chat.model.entity.Message;
import com.example.fauna.chat.model.enums.MessageReact;
import com.example.fauna.chat.repository.ChatRepository;
import com.example.fauna.chat.repository.MessageRepository;
import com.example.fauna.partner.model.dto.CreatePartnerRequestDTO;
import com.example.fauna.partner.model.entity.PetMatch;
import com.example.fauna.partner.model.entity.PetPartnerRequest;
import com.example.fauna.partner.model.enums.PartnerRequestStatus;
import com.example.fauna.partner.repository.PetMatchRepository;
import com.example.fauna.partner.repository.PetPartnerRequestRepository;
import com.example.fauna.pet.model.entity.Pet;
import com.example.fauna.pet.model.enums.Gender;
import com.example.fauna.pet.model.enums.PetSpecies;
import com.example.fauna.pet.service.contract.IPetService;
import com.example.fauna.social.repository.BlockRepository;
import com.example.fauna.social.repository.FollowRepository;
import com.example.fauna.support.IntegrationTestBase;
import com.example.fauna.support.TestDataUtil;
import com.example.fauna.user.model.entity.User;
import com.example.fauna.user.model.misc.UserPrincipal;
import com.example.fauna.user.repository.UserRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.cache.Cache;
import org.springframework.cache.CacheManager;
import org.springframework.http.MediaType;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;

import java.util.UUID;

import static com.example.fauna._common.constant.CommonConstants.PARTNER_FEED_CACHE_NAME;
import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.not;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@AutoConfigureMockMvc(addFilters = false)
class BlockLifecycleIntegrationTests extends IntegrationTestBase {

    @Autowired private UserRepository userRepository;
    @Autowired private FollowRepository followRepository;
    @Autowired private BlockRepository blockRepository;
    @Autowired private IPetService petService;
    @Autowired private PetPartnerRequestRepository requestRepository;
    @Autowired private PetMatchRepository matchRepository;
    @Autowired private ChatRepository chatRepository;
    @Autowired private MessageRepository messageRepository;
    @Autowired private ActivityRepository activityRepository;
    @Autowired private ActivityReactionRepository activityReactionRepository;
    @Autowired private CacheManager cacheManager;

    private User createUser(String username) {
        return userRepository.save(TestDataUtil.createTestUser(username));
    }

    private Pet createPet(User owner, String name, Gender gender) {
        return petService.savePet(TestDataUtil.createTestPet(
                owner.getUserId(), name, PetSpecies.DOG, gender, 24));
    }

    private PetMatch createMatch(Pet first, Pet second) {
        UUID petAId = first.getPetId().compareTo(second.getPetId()) <= 0
                ? first.getPetId() : second.getPetId();
        UUID petBId = first.getPetId().compareTo(second.getPetId()) <= 0
                ? second.getPetId() : first.getPetId();
        return matchRepository.save(PetMatch.builder().petAId(petAId).petBId(petBId).build());
    }

    private PetPartnerRequest createPendingRequest(Pet fromPet, User fromOwner, Pet toPet, User toOwner) {
        return requestRepository.save(PetPartnerRequest.builder()
                .fromPetId(fromPet.getPetId())
                .toPetId(toPet.getPetId())
                .fromOwnerId(fromOwner.getUserId())
                .toOwnerId(toOwner.getUserId())
                .status(PartnerRequestStatus.PENDING)
                .build());
    }

    private Activity createNewPetActivity(User author, Pet pet) {
        return activityRepository.save(Activity.builder()
                .authorId(author.getUserId())
                .type(ActivityType.NEW_PET)
                .subjectPetId(pet.getPetId())
                .build());
    }

    private void authAs(User user) {
        UserPrincipal principal = new UserPrincipal(user);
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(principal, null, principal.getAuthorities()));
    }

    @Test
    void blockingCleansActiveRelationshipsAndStopsInteractionsInBothDirections() throws Exception {
        User userA = createUser("blockLifecycleA");
        User userB = createUser("blockLifecycleB");
        User unrelatedUser = createUser("blockLifecycleC");

        followRepository.save(TestDataUtil.follow(userA.getUserId(), userB.getUserId()));
        followRepository.save(TestDataUtil.follow(userB.getUserId(), userA.getUserId()));
        followRepository.save(TestDataUtil.follow(userA.getUserId(), unrelatedUser.getUserId()));

        Pet matchedA = createPet(userA, "matched-a", Gender.MALE);
        Pet matchedB = createPet(userB, "matched-b", Gender.FEMALE);
        Pet unrelatedMatchedA = createPet(userA, "matched-a-unrelated", Gender.MALE);
        Pet unrelatedMatchedC = createPet(unrelatedUser, "matched-c-unrelated", Gender.FEMALE);
        PetMatch blockedPairMatch = createMatch(matchedA, matchedB);
        PetMatch unrelatedMatch = createMatch(unrelatedMatchedA, unrelatedMatchedC);

        Pet requestFromA = createPet(userA, "request-from-a", Gender.MALE);
        Pet requestToB = createPet(userB, "request-to-b", Gender.FEMALE);
        Pet requestFromB = createPet(userB, "request-from-b", Gender.MALE);
        Pet requestToA = createPet(userA, "request-to-a", Gender.FEMALE);
        Pet unrelatedRequestFromA = createPet(userA, "request-a-unrelated", Gender.MALE);
        Pet unrelatedRequestToC = createPet(unrelatedUser, "request-c-unrelated", Gender.FEMALE);
        PetPartnerRequest requestAToB = createPendingRequest(requestFromA, userA, requestToB, userB);
        PetPartnerRequest requestBToA = createPendingRequest(requestFromB, userB, requestToA, userA);
        PetPartnerRequest unrelatedRequest = createPendingRequest(
                unrelatedRequestFromA, userA, unrelatedRequestToC, unrelatedUser);

        Pet feedPetA = createPet(userA, "feed-a", Gender.MALE);
        Pet feedPetB = createPet(userB, "feed-b", Gender.FEMALE);
        Pet feedPetC = createPet(unrelatedUser, "feed-c", Gender.FEMALE);

        Chat blockedPairChat = chatRepository.save(TestDataUtil.chat(userA.getUserId(), userB.getUserId()));
        Chat unrelatedChat = chatRepository.save(TestDataUtil.chat(userA.getUserId(), unrelatedUser.getUserId()));
        Message messageFromA = messageRepository.save(
                TestDataUtil.message(blockedPairChat.getChatId(), userA.getUserId(), "from A"));
        Message messageFromB = TestDataUtil.message(
                blockedPairChat.getChatId(), userB.getUserId(), "from B");
        messageFromB.setReaction(MessageReact.LIKE);
        messageFromB = messageRepository.save(messageFromB);

        Activity activityA = createNewPetActivity(userA, requestToA);
        Activity activityB = createNewPetActivity(userB, requestToB);
        Activity unrelatedActivity = createNewPetActivity(unrelatedUser, unrelatedRequestToC);
        activityReactionRepository.save(ActivityReaction.builder()
                .activityId(activityB.getId())
                .userId(userA.getUserId())
                .reactionType(ActivityReactionType.LOVE)
                .build());

        authAs(userA);
        mockMvc.perform(get("/api/partner/feed")
                        .param("petId", feedPetA.getPetId().toString())
                        .param("size", "50"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[*].pet.petId", hasItem(feedPetB.getPetId().toString())))
                .andExpect(jsonPath("$.content[*].pet.petId", hasItem(feedPetC.getPetId().toString())));

        Cache partnerFeedCache = cacheManager.getCache(PARTNER_FEED_CACHE_NAME);
        assertNotNull(partnerFeedCache);
        partnerFeedCache.put("block-lifecycle-sentinel", "cached");

        mockMvc.perform(post("/api/friends/block/{userId}", userB.getUserId()))
                .andExpect(status().isCreated());

        assertTrue(blockRepository.existsByBlockerIdAndBlockedId(userA.getUserId(), userB.getUserId()));
        assertFalse(followRepository.existsByFollowerIdAndFollowedId(userA.getUserId(), userB.getUserId()));
        assertFalse(followRepository.existsByFollowerIdAndFollowedId(userB.getUserId(), userA.getUserId()));
        assertTrue(followRepository.existsByFollowerIdAndFollowedId(
                userA.getUserId(), unrelatedUser.getUserId()));

        assertEquals(PartnerRequestStatus.CANCELLED,
                requestRepository.findById(requestAToB.getId()).orElseThrow().getStatus());
        assertEquals(PartnerRequestStatus.CANCELLED,
                requestRepository.findById(requestBToA.getId()).orElseThrow().getStatus());
        assertEquals(PartnerRequestStatus.PENDING,
                requestRepository.findById(unrelatedRequest.getId()).orElseThrow().getStatus());

        assertNotNull(matchRepository.findById(blockedPairMatch.getId()).orElseThrow().getEndedAt());
        assertNull(matchRepository.findById(unrelatedMatch.getId()).orElseThrow().getEndedAt());
        assertNull(partnerFeedCache.get("block-lifecycle-sentinel"));

        mockMvc.perform(post("/api/friends/follow/{userId}", userB.getUserId()))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/api/user/auth/{id}", userB.getUserId()))
                .andExpect(status().isForbidden());
        mockMvc.perform(post("/api/chats/user/{userId}", userB.getUserId()))
                .andExpect(status().isForbidden());
        mockMvc.perform(post("/api/messages/send")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(SendMessageDTO.builder()
                                .chatId(blockedPairChat.getChatId())
                                .content("blocked send from A")
                                .isFile(false)
                                .build())))
                .andExpect(status().isForbidden());
        mockMvc.perform(patch("/api/messages/{messageId}/content", messageFromA.getMessageId())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(UpdateMessageContentDTO.builder()
                                .content("blocked edit")
                                .build())))
                .andExpect(status().isForbidden());
        mockMvc.perform(delete("/api/messages/{messageId}", messageFromA.getMessageId()))
                .andExpect(status().isForbidden());
        mockMvc.perform(put("/api/messages/{messageId}/reaction", messageFromB.getMessageId())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(UpdateMessageReactDTO.builder()
                                .messageReact(MessageReact.LOVE)
                                .build())))
                .andExpect(status().isForbidden());
        mockMvc.perform(delete("/api/messages/{messageId}/reaction", messageFromB.getMessageId()))
                .andExpect(status().isForbidden());
        mockMvc.perform(put("/api/activities/{activityId}/reactions", activityB.getId())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(UpdateActivityReactionDTO.builder()
                                .reactionType(ActivityReactionType.LIKE)
                                .build())))
                .andExpect(status().isForbidden());
        mockMvc.perform(delete("/api/activities/{activityId}/reactions", activityB.getId()))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/api/activities/{activityId}/reactions", activityB.getId()))
                .andExpect(status().isForbidden());
        mockMvc.perform(post("/api/partner/requests")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                new CreatePartnerRequestDTO(requestFromA.getPetId(), requestToB.getPetId()))))
                .andExpect(status().isForbidden());
        mockMvc.perform(post("/api/partner/requests/{requestId}/accept", requestBToA.getId()))
                .andExpect(status().isBadRequest());

        authAs(userB);
        mockMvc.perform(post("/api/friends/follow/{userId}", userA.getUserId()))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/api/user/auth/{id}", userA.getUserId()))
                .andExpect(status().isForbidden());
        mockMvc.perform(post("/api/chats/user/{userId}", userA.getUserId()))
                .andExpect(status().isForbidden());
        mockMvc.perform(post("/api/messages/send")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(SendMessageDTO.builder()
                                .chatId(blockedPairChat.getChatId())
                                .content("blocked send from B")
                                .isFile(false)
                                .build())))
                .andExpect(status().isForbidden());
        mockMvc.perform(put("/api/activities/{activityId}/reactions", activityA.getId())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(UpdateActivityReactionDTO.builder()
                                .reactionType(ActivityReactionType.LIKE)
                                .build())))
                .andExpect(status().isForbidden());
        mockMvc.perform(post("/api/partner/requests")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                new CreatePartnerRequestDTO(requestFromB.getPetId(), requestToA.getPetId()))))
                .andExpect(status().isForbidden());

        authAs(userA);
        mockMvc.perform(get("/api/messages/chat/{chatId}", blockedPairChat.getChatId()))
                .andExpect(status().isOk());
        mockMvc.perform(get("/api/user/auth/{id}", unrelatedUser.getUserId()))
                .andExpect(status().isOk());
        mockMvc.perform(post("/api/chats/user/{userId}", unrelatedUser.getUserId()))
                .andExpect(status().isCreated());
        mockMvc.perform(post("/api/messages/send")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(SendMessageDTO.builder()
                                .chatId(unrelatedChat.getChatId())
                                .content("allowed unrelated send")
                                .isFile(false)
                                .build())))
                .andExpect(status().isOk());
        mockMvc.perform(put("/api/activities/{activityId}/reactions", unrelatedActivity.getId())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(UpdateActivityReactionDTO.builder()
                                .reactionType(ActivityReactionType.LIKE)
                                .build())))
                .andExpect(status().isOk());

        mockMvc.perform(get("/api/user/auth/suggested").param("size", "20"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[*].userId", hasItem(unrelatedUser.getUserId().toString())))
                .andExpect(jsonPath("$.content[*].userId", not(hasItem(userB.getUserId().toString()))));
        mockMvc.perform(get("/api/activities/feed").param("size", "20"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[*].author.userId", hasItem(unrelatedUser.getUserId().toString())))
                .andExpect(jsonPath("$.content[*].author.userId", not(hasItem(userB.getUserId().toString()))));
        mockMvc.perform(get("/api/partner/feed")
                        .param("petId", feedPetA.getPetId().toString())
                        .param("size", "50"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[*].pet.petId", hasItem(feedPetC.getPetId().toString())))
                .andExpect(jsonPath("$.content[*].pet.petId", not(hasItem(feedPetB.getPetId().toString()))));

        assertTrue(chatRepository.findById(blockedPairChat.getChatId()).isPresent());
        assertEquals("from A", messageRepository.findById(messageFromA.getMessageId()).orElseThrow().getContent());
        assertEquals(MessageReact.LIKE,
                messageRepository.findById(messageFromB.getMessageId()).orElseThrow().getReaction());
        assertTrue(activityReactionRepository.findByActivityIdAndUserId(
                activityB.getId(), userA.getUserId()).isPresent());
        assertEquals(2L, jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM messages WHERE chat_id = ? AND deleted_at IS NULL",
                Long.class,
                blockedPairChat.getChatId()));

        mockMvc.perform(delete("/api/chats/{chatId}", blockedPairChat.getChatId()))
                .andExpect(status().isNoContent());
    }
}
