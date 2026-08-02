package com.example.fauna.chat.controller;

import com.example.fauna.chat.model.dto.UpdateUserChatDTO;
import com.example.fauna.chat.model.entity.Chat;
import com.example.fauna.chat.model.entity.UserChat;
import com.example.fauna.chat.repository.ChatRepository;
import com.example.fauna.chat.repository.UserChatRepository;
import com.example.fauna.support.IntegrationTestBase;
import com.example.fauna.support.TestDataUtil;
import com.example.fauna.user.model.entity.User;
import com.example.fauna.user.model.misc.UserPrincipal;
import com.example.fauna.user.repository.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.web.servlet.MvcResult;

import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

import static org.hamcrest.collection.IsCollectionWithSize.hasSize;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@AutoConfigureMockMvc(addFilters = false)
public class ChatControllerIntegrationTests extends IntegrationTestBase {

    @Autowired private UserRepository userRepository;
    @Autowired private ChatRepository chatRepository;
    @Autowired private UserChatRepository userChatRepository;

    private User userA;
    private User userB;
    private User userC;
    private Chat chatAB;
    private UserChat userAChatAB;
    private UserChat userBChatAB;

    private void authAs(User user) {
        UserPrincipal principal = new UserPrincipal(user);
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(principal, null, principal.getAuthorities()));
    }

    @BeforeEach
    void setup() {
        userA = userRepository.save(TestDataUtil.createTestUser("userA"));
        userB = userRepository.save(TestDataUtil.createTestUser("userB"));
        userC = userRepository.save(TestDataUtil.createTestUser("userC"));

        authAs(userA);

        chatAB = chatRepository.save(Chat.builder()
                .user1Id(userA.getUserId())
                .user2Id(userB.getUserId())
                .build());

        userAChatAB = userChatRepository.save(TestDataUtil.userChat(chatAB.getChatId(), userA.getUserId()));
        userBChatAB = userChatRepository.save(TestDataUtil.userChat(chatAB.getChatId(), userB.getUserId()));
    }

    @Test
    void createChatIfNotExists_Success() throws Exception {
        mockMvc.perform(post("/api/chats/user/{user2Id}", userC.getUserId()))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.user1Id").value(userA.getUserId().toString()))
                .andExpect(jsonPath("$.user2Id").value(userC.getUserId().toString()));

        assertEquals(2, chatRepository.count());
        assertEquals(4, userChatRepository.count());
    }

    @Test
    void createChatIfNotExists_WithExistingChat_ReturnsExistingChat() throws Exception {
        mockMvc.perform(post("/api/chats/user/{user2Id}", userB.getUserId()))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.chatId").value(chatAB.getChatId().toString()));

        assertEquals(1, chatRepository.count());
    }

    @Test
    void createChatIfNotExists_WithSelf_ShouldFail() throws Exception {
        mockMvc.perform(post("/api/chats/user/{user2Id}", userA.getUserId()))
                .andExpect(status().isBadRequest());
    }

    @Test
    void createChatIfNotExists_WithNonExistentUser_ShouldFail() throws Exception {
        mockMvc.perform(post("/api/chats/user/{user2Id}", UUID.randomUUID()))
                .andExpect(status().isNotFound());
    }

    @Test
    void getChatById_Success() throws Exception {
        mockMvc.perform(get("/api/chats/{chatId}", chatAB.getChatId()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.chatId").value(chatAB.getChatId().toString()))
                .andExpect(jsonPath("$.user1Id").value(userA.getUserId().toString()))
                .andExpect(jsonPath("$.user2Id").value(userB.getUserId().toString()));
    }

    @Test
    void getChatById_NonExistentChat_ShouldFail() throws Exception {
        mockMvc.perform(get("/api/chats/{chatId}", UUID.randomUUID()))
                .andExpect(status().isNotFound());
    }

    @Test
    void getUserChatByChatId_Success() throws Exception {
        mockMvc.perform(get("/api/chats/{chatId}/user-chat", chatAB.getChatId()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.userChatId").value(userAChatAB.getUserChatId().toString()))
                .andExpect(jsonPath("$.chatId").value(chatAB.getChatId().toString()))
                .andExpect(jsonPath("$.userId").value(userA.getUserId().toString()))
                .andExpect(jsonPath("$.pinned").value(false))
                .andExpect(jsonPath("$.muted").value(false))
                .andExpect(jsonPath("$.unread").doesNotExist());
    }

    @Test
    void getUserChatByChatId_NonExistentUserChat_ShouldFail() throws Exception {
        mockMvc.perform(get("/api/chats/{chatId}/user-chat", UUID.randomUUID()))
                .andExpect(status().isNotFound());
    }

    @Test
    void getUserChats_Success() throws Exception {
        mockMvc.perform(get("/api/chats"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(1)))
                .andExpect(jsonPath("$[0].chatId").value(chatAB.getChatId().toString()));
    }

    @Test
    void partialUpdateUserChat_Success() throws Exception {
        UpdateUserChatDTO updateDTO = new UpdateUserChatDTO();
        updateDTO.setPinned(true);
        updateDTO.setMuted(true);

        mockMvc.perform(patch("/api/chats/{chatId}", chatAB.getChatId())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(updateDTO)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.pinned").value(true))
                .andExpect(jsonPath("$.muted").value(true));

        UserChat updatedUserChat = userChatRepository.findByChatIdAndUserId(
                chatAB.getChatId(), userA.getUserId()).orElseThrow();
        assertTrue(updatedUserChat.getPinned());
        assertTrue(updatedUserChat.getMuted());
    }

    @Test
    void deleteUserChatById_Success() throws Exception {
        mockMvc.perform(delete("/api/chats/user/{userChatId}", userAChatAB.getUserChatId()))
                .andExpect(status().isNoContent());

        assertFalse(userChatRepository.existsById(userAChatAB.getUserChatId()));
        assertTrue(userChatRepository.existsById(userBChatAB.getUserChatId()));
    }

    @Test
    void deleteUserChatById_NonExistentUserChat_ShouldFail() throws Exception {
        mockMvc.perform(delete("/api/chats/user/{userChatId}", UUID.randomUUID()))
                .andExpect(status().isNotFound());
    }

    @Test
    void deleteUserChatById_NotOwner_ShouldFail() throws Exception {
        mockMvc.perform(delete("/api/chats/user/{userChatId}", userBChatAB.getUserChatId()))
                .andExpect(status().isForbidden());

        assertTrue(userChatRepository.existsById(userBChatAB.getUserChatId()));
    }

    @Test
    void createChatIfNotExists_concurrentDoubleCreate_oneChatBothOk() throws Exception {
        CountDownLatch start = new CountDownLatch(1);
        CountDownLatch done = new CountDownLatch(2);
        AtomicInteger created = new AtomicInteger();

        Runnable task = () -> {
            try {
                start.await(30, TimeUnit.SECONDS);
                authAs(userA);
                MvcResult result = mockMvc.perform(post("/api/chats/user/{user2Id}", userC.getUserId()))
                        .andReturn();
                if (result.getResponse().getStatus() == 201) {
                    created.incrementAndGet();
                }
            } catch (Exception ignored) {
                // uniqueness race handled in service; DB assert is source of truth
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

        Integer chatRows = jdbcTemplate.queryForObject(
                """
                SELECT COUNT(*) FROM chats
                WHERE deleted_at IS NULL
                  AND ((user1_id = ? AND user2_id = ?) OR (user1_id = ? AND user2_id = ?))
                """,
                Integer.class,
                userA.getUserId(), userC.getUserId(),
                userC.getUserId(), userA.getUserId());
        Integer userChatRows = jdbcTemplate.queryForObject(
                """
                SELECT COUNT(*) FROM user_chats uc
                JOIN chats c ON c.chat_id = uc.chat_id
                WHERE uc.deleted_at IS NULL AND c.deleted_at IS NULL
                  AND ((c.user1_id = ? AND c.user2_id = ?) OR (c.user1_id = ? AND c.user2_id = ?))
                """,
                Integer.class,
                userA.getUserId(), userC.getUserId(),
                userC.getUserId(), userA.getUserId());

        assertEquals(1, chatRows);
        assertEquals(2, userChatRows);
        assertEquals(2, created.get());
    }
}
