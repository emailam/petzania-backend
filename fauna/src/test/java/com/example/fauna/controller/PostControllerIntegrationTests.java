package com.example.fauna.controller;


import com.example.fauna.TestDataUtil;
import com.example.fauna.model.dto.petpost.CreatePetPostDTO;
import com.example.fauna.model.dto.petpost.UpdatePetPostDTO;
import com.example.fauna.model.entity.adoption_and_breeding.PetPost;
import com.example.fauna.model.entity.adoption_and_breeding.PetPostReaction;
import com.example.fauna.model.entity.friends_and_chats.Block;
import com.example.fauna.model.entity.friends_and_chats.Follow;
import com.example.fauna.model.entity.user_management.Pet;
import com.example.fauna.model.entity.user_management.User;
import com.example.fauna.model.enumeration.*;
import com.example.fauna.model.entity.principal.UserPrincipal;
import com.example.fauna.repository.adoption_and_breeding.PetPostReactionRepository;
import com.example.fauna.repository.adoption_and_breeding.PetPostRepository;
import com.example.fauna.repository.friends_and_chats.BlockRepository;
import com.example.fauna.repository.friends_and_chats.FollowRepository;
import com.example.fauna.repository.user_management.PetRepository;
import com.example.fauna.repository.user_management.UserRepository;
import com.example.fauna.support.IntegrationTestBase;
import com.fasterxml.jackson.databind.SerializationFeature;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.*;

import static org.hamcrest.Matchers.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;


@AutoConfigureMockMvc(addFilters = false)
@Transactional
public class PetPostControllerIntegrationTests extends IntegrationTestBase {

    @Autowired
    private UserRepository userRepository;
    @Autowired
    private PetPostRepository petPostRepository;

    @Autowired
    private PetPostReactionRepository petPostReactionRepository;

    @Autowired
    private PetRepository petRepository;

    @Autowired
    private BlockRepository blockRepository;

    @Autowired
    private FollowRepository followRepository;

    @Autowired
    private EntityManager entityManager;

    private User userA;
    private User userB;
    private User userC;
    private PetPost adoptionPost;
    private PetPost breedingPost;
    private Pet testPet;

    @BeforeEach
    void configureObjectMapperForDates() {
        objectMapper.registerModule(new JavaTimeModule());
        objectMapper.disable(SerializationFeature.WRITE_DATES_AS_TIMESTAMPS);
    }

    @BeforeEach
    void setup() {
        // Clean up first
        petPostRepository.deleteAll();
        blockRepository.deleteAll();
        userRepository.deleteAll();

        // Create test users
        userA = userRepository.save(TestDataUtil.createTestUser("userA"));
        userB = userRepository.save(TestDataUtil.createTestUser("userB"));
        userC = userRepository.save(TestDataUtil.createTestUser("userC"));

        // Set up security context for userA by default
        UserPrincipal userPrincipal = new UserPrincipal(userA);
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(
                        userPrincipal,
                        null,
                        userPrincipal.getAuthorities()
                )
        );

        // Create test pet
        testPet = TestDataUtil.createTestPet(userA, "Buddy", PetSpecies.DOG, Gender.MALE, 24); // 2 years old
        petRepository.save(testPet);
        // Create test posts
        adoptionPost = petPostRepository.save(PetPost.builder()
                .ownerId(userA.getUserId())
                .petId(testPet.getPetId())
                .postStatus(PetPostStatus.AVAILABLE)
                .description("Looking for a loving home")
                .latitude(40.7128)
                .longitude(-74.0060)
                .reacts(0)
.build());

        Pet testPet2 = TestDataUtil.createTestPet(userB, "Luna", PetSpecies.CAT, Gender.FEMALE, 36);
        petRepository.save(testPet2);

        breedingPost = petPostRepository.save(PetPost.builder()
                .ownerId(userB.getUserId())
                .petId(testPet2.getPetId())
                .postStatus(PetPostStatus.AVAILABLE)
                .description("Purebred Persian cat for breeding")
                .latitude(34.0522)
                .longitude(-118.2437)
                .reacts(1)
.build());

        // userA already reacted to breedingPost.
        petPostReactionRepository.save(PetPostReaction.builder()
                .userId(userA.getUserId())
                .postId(breedingPost.getPostId())
                .build());
    }
    @AfterEach
    void tearDown() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void createPetPost_Success() throws Exception {
        Pet maxPet = petRepository.save(
                TestDataUtil.createTestPet(userA, "Max", PetSpecies.DOG, Gender.MALE, 12));

        setupSecurityContext(userA);
        CreatePetPostDTO createDTO = new CreatePetPostDTO();
        createDTO.setPetId(maxPet.getPetId());
        createDTO.setDescription("Friendly dog needs home");
        createDTO.setLatitude(-14.2350);
        createDTO.setLongitude(-51.9253);

        mockMvc.perform(post("/api/pet-posts")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(createDTO)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.ownerId").value(userA.getUserId().toString()))
                .andExpect(jsonPath("$.petDTO.name").value("Max"))
                .andExpect(jsonPath("$.petDTO.petId").value(maxPet.getPetId().toString()))
                .andExpect(jsonPath("$.petDTO.age").exists())
                .andExpect(jsonPath("$.description").value("Friendly dog needs home"))
                .andExpect(jsonPath("$.postStatus").value("AVAILABLE"))
                .andExpect(jsonPath("$.reacts").value(0))
                .andExpect(jsonPath("$.createdAt").exists())
                .andExpect(jsonPath("$.latitude").exists())
                .andExpect(jsonPath("$.longitude").exists());

        assertEquals(3, petPostRepository.count());
        assertEquals(2, petRepository.count());
    }

    @Test
    void createPetPost_NotOwnPet_Forbidden() throws Exception {
        Pet userBPet = petRepository.findAll().stream()
                .filter(p -> p.getUserId().equals(userB.getUserId()))
                .findFirst()
                .orElseThrow();

        setupSecurityContext(userA);
        CreatePetPostDTO createDTO = new CreatePetPostDTO();
        createDTO.setPetId(userBPet.getPetId());
        createDTO.setDescription("Should fail");
        createDTO.setLatitude(0.0);
        createDTO.setLongitude(0.0);

        mockMvc.perform(post("/api/pet-posts")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(createDTO)))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.message").value("You can only create posts for your own pets"));
    }

    @Test
    void createPetPost_PetNotFound() throws Exception {
        setupSecurityContext(userA);
        CreatePetPostDTO createDTO = new CreatePetPostDTO();
        createDTO.setPetId(UUID.randomUUID());
        createDTO.setLatitude(0.0);
        createDTO.setLongitude(0.0);

        mockMvc.perform(post("/api/pet-posts")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(createDTO)))
                .andExpect(status().isNotFound());
    }


    @Test
    void createPetPost_ValidationErrors() throws Exception {
        // Test missing required fields
        CreatePetPostDTO createDTO = new CreatePetPostDTO();

        mockMvc.perform(post("/api/pet-posts")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(createDTO)))
                .andExpect(status().isNotAcceptable())
                .andExpect(jsonPath("$.status").value(406))
                .andExpect(jsonPath("$.error").value("Not Acceptable"))
                .andExpect(jsonPath("$.message").isArray())
                .andExpect(jsonPath("$.message[*].field").value(hasItems("petId", "latitude", "longitude")))
                .andExpect(jsonPath("$.message[*].message").value(hasItems("Pet ID is required.", "Latitude is required.", "Longitude is required.")));
    }

    @Test
    void createPetPost_NoAuthentication() throws Exception {
        SecurityContextHolder.clearContext();

        CreatePetPostDTO createDTO = new CreatePetPostDTO();
        createDTO.setPetId(testPet.getPetId());
        createDTO.setLatitude(35.8617);
        createDTO.setLongitude(104.1954);

        mockMvc.perform(post("/api/pet-posts")
                        .contentType(MediaType.APPLICATION_JSON)
                        .accept(MediaType.APPLICATION_JSON)           // ← add this
                        .content(objectMapper.writeValueAsString(createDTO)))
                .andExpect(status().isNotFound());
    }

    @Test
    void getPetPostById_Success() throws Exception {
        mockMvc.perform(get("/api/pet-posts/{petPostId}", adoptionPost.getPostId()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.postId").value(adoptionPost.getPostId().toString()))
                .andExpect(jsonPath("$.petDTO.name").value("Buddy"))
                .andExpect(jsonPath("$.petDTO.petId").value(testPet.getPetId().toString()))
                .andExpect(jsonPath("$.petDTO.age").value("2 years"));
    }

    @Test
    void getPetPostById_NotFound() throws Exception {
        UUID nonExistentId = UUID.randomUUID();

        mockMvc.perform(get("/api/pet-posts/{petPostId}", nonExistentId))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.status").value(404))
                .andExpect(jsonPath("$.message").value("Pet post not found with id: " + nonExistentId));
    }

    @Test
    void getAllPetPostsByUserId_Success() throws Exception {
        mockMvc.perform(get("/api/pet-posts/user/{userId}", userA.getUserId())
                        .param("page", "0")
                        .param("size", "10"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content").isArray())
                .andExpect(jsonPath("$.content", hasSize(1)))
                .andExpect(jsonPath("$.content[0].ownerId").value(userA.getUserId().toString()))
                .andExpect(jsonPath("$.totalElements").value(1))
                .andExpect(jsonPath("$.totalPages").value(1))
                .andExpect(jsonPath("$.number").value(0));
    }

    @Test
    void getAllPetPostsByUserId_BlockedUser_Forbidden() throws Exception {
        // Create a block relationship
        blockRepository.save(Block.builder()
                .blockerId(userA.getUserId())
                .blockedId(userB.getUserId())
                .createdAt(Instant.now())
                .build());

        mockMvc.perform(get("/api/pet-posts/user/{userId}", userB.getUserId())
                        .param("page", "0")
                        .param("size", "10"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.status").value(403))
                .andExpect(jsonPath("$.message").value("Operation blocked due to existing block relationship"));
    }

    @Test
    void updatePetPost_PartialUpdate() throws Exception {
        // Test updating only post description
        UpdatePetPostDTO updateDTO = new UpdatePetPostDTO();
        updateDTO.setDescription("Only updating description");

        mockMvc.perform(patch("/api/pet-posts/{petPostId}", adoptionPost.getPostId())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(updateDTO)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.description").value("Only updating description"))
                .andExpect(jsonPath("$.petDTO.name").value("Buddy")) // Unchanged
                .andExpect(jsonPath("$.postStatus").value("AVAILABLE")); // Unchanged
    }

    @Test
    void updatePetPost_UpdatesPostFields() throws Exception {
        UpdatePetPostDTO updateDTO = new UpdatePetPostDTO();
        updateDTO.setDescription("Updated post description");
        updateDTO.setLatitude(35.8617);
        updateDTO.setLongitude(104.1954);
        updateDTO.setPostStatus(PetPostStatus.COMPLETED);

        mockMvc.perform(patch("/api/pet-posts/{petPostId}", adoptionPost.getPostId())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(updateDTO)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.petDTO.name").value("Buddy"))
                .andExpect(jsonPath("$.description").value("Updated post description"))
                .andExpect(jsonPath("$.latitude").value(35.8617))
                .andExpect(jsonPath("$.longitude").value(104.1954))
                .andExpect(jsonPath("$.postStatus").value("COMPLETED"))
                .andExpect(jsonPath("$.updatedAt").exists());
    }

    @Test
    void updatePetPost_NotOwner_Forbidden() throws Exception {
        setupSecurityContext(userB);

        UpdatePetPostDTO updateDTO = new UpdatePetPostDTO();
        updateDTO.setDescription("Trying to update someone else's post");

        mockMvc.perform(patch("/api/pet-posts/{petPostId}", adoptionPost.getPostId())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(updateDTO)))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.status").value(403))
                .andExpect(jsonPath("$.message").value("You can only update your own posts"));
    }

    @Test
    void deletePetPost_Success() throws Exception {
        UUID postId = adoptionPost.getPostId();

        mockMvc.perform(delete("/api/pet-posts/{petPostId}", postId))
                .andExpect(status().isNoContent());

        // Verify post was deleted
        assertFalse(petPostRepository.existsById(postId));
        assertEquals(1, petPostRepository.count()); // Only breedingPost remains
    }

    @Test
    void deletePetPost_NotOwner_Forbidden() throws Exception {
        setupSecurityContext(userB);

        mockMvc.perform(delete("/api/pet-posts/{petPostId}", adoptionPost.getPostId()))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.status").value(403))
                .andExpect(jsonPath("$.message").value("You can only delete your own posts"));

        // Verify post was NOT deleted
        assertTrue(petPostRepository.existsById(adoptionPost.getPostId()));
    }

    @Test
    void deletePetPost_NotFound() throws Exception {
        UUID nonExistentId = UUID.randomUUID();

        mockMvc.perform(delete("/api/pet-posts/{petPostId}", nonExistentId))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.status").value(404))
                .andExpect(jsonPath("$.message").value("Pet post not found: " + nonExistentId));
    }

    @Test
    void toggleReact_AddReaction_Success() throws Exception {
        setupSecurityContext(userB);

        mockMvc.perform(put("/api/pet-posts/{petPostId}/react", adoptionPost.getPostId()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.reacts").value(1))
                .andExpect(jsonPath("$.reactedByMe").value(true));

        // Verify in database
        PetPost updated = petPostRepository.findById(adoptionPost.getPostId()).orElseThrow();
        assertEquals(1, updated.getReacts());
        assertTrue(petPostReactionRepository.findByPostIdAndUserId(
                adoptionPost.getPostId(), userB.getUserId()).isPresent());
    }

    @Test
    void toggleReact_RemoveReaction_Success() throws Exception {
        // UserA already reacted to breedingPost in setup
        setupSecurityContext(userA);
        mockMvc.perform(put("/api/pet-posts/{petPostId}/react", breedingPost.getPostId()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.reacts").value(0))
                .andExpect(jsonPath("$.reactedByMe").value(false));

        // Verify in database
        PetPost updated = petPostRepository.findById(breedingPost.getPostId()).orElseThrow();
        assertEquals(0, updated.getReacts());
        assertTrue(petPostReactionRepository.findByPostIdAndUserId(
                breedingPost.getPostId(), userA.getUserId()).isEmpty());
    }

    @Test
    void toggleReact_MultipleUsersReacting() throws Exception {
        // First user reacts
        setupSecurityContext(userB);
        mockMvc.perform(put("/api/pet-posts/{petPostId}/react", adoptionPost.getPostId()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.reacts").value(1));

        // Second user reacts
        setupSecurityContext(userC);
        mockMvc.perform(put("/api/pet-posts/{petPostId}/react", adoptionPost.getPostId()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.reacts").value(2))
                .andExpect(jsonPath("$.reactedByMe").value(true));
    }

    @Test
    void getPostReactions_ReturnsPaginatedUsers() throws Exception {
        setupSecurityContext(userB);
        mockMvc.perform(put("/api/pet-posts/{petPostId}/react", adoptionPost.getPostId()))
                .andExpect(status().isOk());

        setupSecurityContext(userC);
        mockMvc.perform(put("/api/pet-posts/{petPostId}/react", adoptionPost.getPostId()))
                .andExpect(status().isOk());

        setupSecurityContext(userA);
        mockMvc.perform(get("/api/pet-posts/{petPostId}/reactions", adoptionPost.getPostId())
                        .param("page", "0")
                        .param("size", "20"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content", hasSize(2)))
                .andExpect(jsonPath("$.content[*].userId", hasItems(
                        userB.getUserId().toString(),
                        userC.getUserId().toString()
                )))
                .andExpect(jsonPath("$.content[*].username", hasItems(userB.getUsername(), userC.getUsername())))
                .andExpect(jsonPath("$.content[*].isFollowing").value(everyItem(is(false))));
    }

    @Test
    void getPostReactions_OrdersFollowedUsersFirstAndSetsIsFollowing() throws Exception {
        followRepository.save(Follow.builder()
                .followerId(userA.getUserId())
                .followedId(userB.getUserId())
                .createdAt(Instant.now())
                .build());

        setupSecurityContext(userC);
        mockMvc.perform(put("/api/pet-posts/{petPostId}/react", adoptionPost.getPostId()))
                .andExpect(status().isOk());

        setupSecurityContext(userB);
        mockMvc.perform(put("/api/pet-posts/{petPostId}/react", adoptionPost.getPostId()))
                .andExpect(status().isOk());

        setupSecurityContext(userA);
        mockMvc.perform(get("/api/pet-posts/{petPostId}/reactions", adoptionPost.getPostId())
                        .param("page", "0")
                        .param("size", "20"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content", hasSize(2)))
                .andExpect(jsonPath("$.content[0].userId").value(userB.getUserId().toString()))
                .andExpect(jsonPath("$.content[0].isFollowing").value(true))
                .andExpect(jsonPath("$.content[1].userId").value(userC.getUserId().toString()))
                .andExpect(jsonPath("$.content[1].isFollowing").value(false));
    }

    @Test
    void getPostReactions_NotFound() throws Exception {
        UUID nonExistentId = UUID.randomUUID();
        setupSecurityContext(userA);

        mockMvc.perform(get("/api/pet-posts/{petPostId}/reactions", nonExistentId))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.message").value("Pet post not found with ID: " + nonExistentId));
    }

    @Test
    void toggleReact_BlockedByPostOwner_Forbidden() throws Exception {
        // Owner blocks user
        blockRepository.save(Block.builder()
                .blockerId(userA.getUserId()) // Post owner
                .blockedId(userB.getUserId())
                .createdAt(Instant.now())
                .build());

        setupSecurityContext(userB);

        mockMvc.perform(put("/api/pet-posts/{petPostId}/react", adoptionPost.getPostId()))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.status").value(403))
                .andExpect(jsonPath("$.message").value("Operation blocked due to existing block relationship"));
    }

    @Test
    void toggleReact_UserBlockedPostOwner_Forbidden() throws Exception {
        // User blocks post owner
        blockRepository.save(Block.builder()
                .blockerId(userB.getUserId())
                .blockedId(userA.getUserId()) // Post owner
                .createdAt(Instant.now())
                .build());

        setupSecurityContext(userB);

        mockMvc.perform(put("/api/pet-posts/{petPostId}/react", adoptionPost.getPostId()))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.status").value(403))
                .andExpect(jsonPath("$.message").value("Operation blocked due to existing block relationship"));
    }

    @Test
    void toggleReact_UserNotFound() throws Exception {
        // Delete the current user to simulate user not found
        userRepository.delete(userA);

        mockMvc.perform(put("/api/pet-posts/{petPostId}/react", breedingPost.getPostId()))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.status").value(404))
                .andExpect(jsonPath("$.message").value("User not found with ID: " + userA.getUserId()));
    }

    @Test
    void testPaginationAndSorting() throws Exception {
        // Create multiple posts with different react counts
        List<PetPost> posts = new ArrayList<>();
        for (int i = 0; i < 25; i++) {
            Pet paginationPet = petRepository.save(
                    TestDataUtil.createTestPet(userA, "Pet" + i, PetSpecies.DOG, Gender.MALE, 24));
            posts.add(petPostRepository.save(PetPost.builder()
                    .ownerId(userA.getUserId())
                    .petId(paginationPet.getPetId())
                    .postStatus(PetPostStatus.AVAILABLE)
                    .description("Test post " + i)
                    .latitude(10.0)
                    .longitude(20.0)
                    .reacts(i % 5) // Different react counts for sorting
.build()));
        }

        // Test first page
        mockMvc.perform(get("/api/pet-posts/user/{userId}", userA.getUserId())
                        .param("page", "0")
                        .param("size", "5"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content", hasSize(5)))
                .andExpect(jsonPath("$.totalElements").value(26)) // 25 new + 1 from setup
                .andExpect(jsonPath("$.totalPages").value(6))
                .andExpect(jsonPath("$.first").value(true))
                .andExpect(jsonPath("$.last").value(false));

        // Test last page
        mockMvc.perform(get("/api/pet-posts/user/{userId}", userA.getUserId())
                        .param("page", "5")
                        .param("size", "5"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content", hasSize(1)))
                .andExpect(jsonPath("$.first").value(false))
                .andExpect(jsonPath("$.last").value(true));
    }

    @Test
    void testInvalidUUIDFormat() throws Exception {
        mockMvc.perform(get("/api/pet-posts/{petPostId}", "invalid-uuid"))
                .andExpect(status().isBadRequest());

        mockMvc.perform(get("/api/pet-posts/user/{userId}", "invalid-uuid"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void testSpecialCharactersInData() throws Exception {
        Pet pet = TestDataUtil.createTestPet(userA, "Max & Buddy's Friend", PetSpecies.DOG, Gender.MALE, 12);
        pet.setBreed("Côte d'Azur Shepherd");
        pet.setDescription("Special chars: <>&\"'{}[]");
        pet = petRepository.save(pet);

        CreatePetPostDTO createDTO = new CreatePetPostDTO();
        createDTO.setPetId(pet.getPetId());
        createDTO.setDescription("Test with émojis 🐕 and special chars: <script>alert('test')</script>");
        createDTO.setLatitude(35.8617);
        createDTO.setLongitude(104.1954);

        mockMvc.perform(post("/api/pet-posts")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(createDTO)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.petDTO.name").value("Max & Buddy's Friend"))
                .andExpect(jsonPath("$.petDTO.breed").value("Côte d'Azur Shepherd"));
    }


    private void setupSecurityContext(User user) {
        UserPrincipal userPrincipal = new UserPrincipal(user);
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(
                        userPrincipal,
                        null,
                        userPrincipal.getAuthorities()
                )
        );
    }

    @Test
    void userDeletionShouldCascadeToPetPosts() {
        User user = userRepository.save(TestDataUtil.createTestUser("cascadeUser"));
        Pet pet1 = petRepository.save(TestDataUtil.createTestPet(user, "CascadePet1", PetSpecies.DOG, Gender.MALE, 12));
        Pet pet2 = petRepository.save(TestDataUtil.createTestPet(user, "CascadePet2", PetSpecies.CAT, Gender.FEMALE, 24));
        PetPost post1 = petPostRepository.save(PetPost.builder()
                .ownerId(user.getUserId())
                .petId(pet1.getPetId())
                .postStatus(PetPostStatus.AVAILABLE)
                .description("Cascade test post 1")
                .latitude(35.8617)
                .longitude(104.1954)
                .reacts(0)
                .build());
        PetPost post2 = petPostRepository.save(PetPost.builder()
                .ownerId(user.getUserId())
                .petId(pet2.getPetId())
                .postStatus(PetPostStatus.AVAILABLE)
                .description("Cascade test post 2")
                .latitude(35.8617)
                .longitude(104.1954)
                .reacts(0)
                .build());

        entityManager.flush();
        entityManager.clear();

        assertTrue(petPostRepository.existsById(post1.getPostId()));
        assertTrue(petPostRepository.existsById(post2.getPostId()));

        userRepository.deleteById(user.getUserId());
        entityManager.flush();

        assertFalse(petPostRepository.existsById(post1.getPostId()));
        assertFalse(petPostRepository.existsById(post2.getPostId()));
    }

}
