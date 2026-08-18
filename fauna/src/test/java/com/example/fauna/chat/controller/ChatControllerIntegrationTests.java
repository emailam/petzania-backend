package com.example.fauna.chat.controller;

import com.example.fauna.chat.model.entity.Chat;
import com.example.fauna.chat.model.entity.Message;
import com.example.fauna.chat.model.enums.MessageStatus;
import com.example.fauna.chat.repository.ChatRepository;
import com.example.fauna.chat.repository.MessageRepository;
import com.example.fauna.support.IntegrationTestBase;
import com.example.fauna.support.TestDataUtil;
import com.example.fauna.user.model.entity.User;
import com.example.fauna.user.model.misc.UserPrincipal;
import com.example.fauna.user.repository.UserRepository;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;

import java.time.Instant;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

import static org.hamcrest.collection.IsCollectionWithSize.hasSize;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@AutoConfigureMockMvc(addFilters = false)
class ChatControllerIntegrationTests extends IntegrationTestBase {

    @Autowired private UserRepository userRepository;
    @Autowired private ChatRepository chatRepository;
    @Autowired private MessageRepository messageRepository;
    @Autowired private EntityManager entityManager;

    private User userA;
    private User userB;
    private User userC;
    private Chat chatAB;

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

        chatAB = chatRepository.save(Chat.builder()
                .user1Id(userA.getUserId())
                .user2Id(userB.getUserId())
                .build());
        authAs(userA);
    }

    @Test
    void createChatIfNotExists_createsSharedChat() throws Exception {
        mockMvc.perform(post("/api/chats/user/{user2Id}", userC.getUserId()))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.otherUserId").value(userC.getUserId().toString()))
                .andExpect(jsonPath("$.otherUserName").value(userC.getName()))
                .andExpect(jsonPath("$.otherUserOnline").value(false))
                .andExpect(jsonPath("$.lastMessageTimestamp").doesNotExist())
                .andExpect(jsonPath("$.user1Id").doesNotExist())
                .andExpect(jsonPath("$.user2Id").doesNotExist());

        assertEquals(2, chatRepository.count());
    }

    @Test
    void createChatIfNotExists_returnsExistingChat() throws Exception {
        mockMvc.perform(post("/api/chats/user/{user2Id}", userB.getUserId()))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.chatId").value(chatAB.getChatId().toString()));

        assertEquals(1, chatRepository.count());
    }

    @Test
    void createChatIfNotExists_rejectsSelfChat() throws Exception {
        mockMvc.perform(post("/api/chats/user/{user2Id}", userA.getUserId()))
                .andExpect(status().isBadRequest());
    }

    @Test
    void createChatIfNotExists_rejectsUnknownUser() throws Exception {
        mockMvc.perform(post("/api/chats/user/{user2Id}", UUID.randomUUID()))
                .andExpect(status().isNotFound());
    }

    @Test
    void getChatById_allowsParticipant() throws Exception {
        mockMvc.perform(get("/api/chats/{chatId}", chatAB.getChatId()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.chatId").value(chatAB.getChatId().toString()))
                .andExpect(jsonPath("$.otherUserId").value(userB.getUserId().toString()))
                .andExpect(jsonPath("$.otherUserName").value(userB.getName()));
    }

    @Test
    void getChatById_rejectsNonParticipant() throws Exception {
        authAs(userC);

        mockMvc.perform(get("/api/chats/{chatId}", chatAB.getChatId()))
                .andExpect(status().isForbidden());
    }

    @Test
    void getChatById_unknownChatReturnsNotFound() throws Exception {
        mockMvc.perform(get("/api/chats/{chatId}", UUID.randomUUID()))
                .andExpect(status().isNotFound());
    }

    @Test
    void getChats_returnsChatsSharedWithCurrentUser() throws Exception {
        Instant sentAt = Instant.parse("2026-08-02T10:15:30Z");
        Message latestMessage = messageRepository.save(Message.builder()
                .chatId(chatAB.getChatId())
                .senderId(userA.getUserId())
                .content("See you at the park")
                .sentAt(sentAt)
                .status(MessageStatus.SENT)
                .isFile(false)
                .build());
        String storedContent = jdbcTemplate.queryForObject(
                "SELECT content FROM messages WHERE message_id = ?",
                String.class,
                latestMessage.getMessageId());
        assertTrue(storedContent.startsWith("enc:v1:"));
        assertNotEquals("See you at the park", storedContent);
        chatRepository.save(Chat.builder()
                .user1Id(userB.getUserId())
                .user2Id(userC.getUserId())
                .build());
        entityManager.clear();

        mockMvc.perform(get("/api/chats"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(1)))
                .andExpect(jsonPath("$[0].chatId").value(chatAB.getChatId().toString()))
                .andExpect(jsonPath("$[0].otherUserId").value(userB.getUserId().toString()))
                .andExpect(jsonPath("$[0].otherUserName").value(userB.getName()))
                .andExpect(jsonPath("$[0].lastMessageContent").value("See you at the park"))
                .andExpect(jsonPath("$[0].lastMessageTimestamp").value(sentAt.toString()))
                .andExpect(jsonPath("$[0].lastMessageStatus").value("SENT"))
                .andExpect(jsonPath("$[0].lastMessageFromCurrentUser").value(true))
                .andExpect(jsonPath("$[0].lastMessageFile").value(false));
    }

    @Test
    void deleteChat_deletesConversationForBothParticipants() throws Exception {
        Message message = messageRepository.save(Message.builder()
                .chatId(chatAB.getChatId())
                .senderId(userA.getUserId())
                .content("shared message")
                .status(MessageStatus.SENT)
                .isFile(false)
                .build());

        mockMvc.perform(delete("/api/chats/{chatId}", chatAB.getChatId()))
                .andExpect(status().isNoContent());

        assertFalse(chatRepository.existsById(chatAB.getChatId()));
        assertFalse(messageRepository.existsById(message.getMessageId()));

        authAs(userB);
        mockMvc.perform(get("/api/chats/{chatId}", chatAB.getChatId()))
                .andExpect(status().isNotFound());
    }

    @Test
    void deleteChat_rejectsNonParticipant() throws Exception {
        authAs(userC);

        mockMvc.perform(delete("/api/chats/{chatId}", chatAB.getChatId()))
                .andExpect(status().isForbidden());

        assertTrue(chatRepository.existsById(chatAB.getChatId()));
    }

    @Test
    void deleteChat_unknownChatReturnsNotFound() throws Exception {
        mockMvc.perform(delete("/api/chats/{chatId}", UUID.randomUUID()))
                .andExpect(status().isNotFound());
    }

    @Test
    void deletedParticipantsCanCreateFreshChat() throws Exception {
        UUID deletedChatId = chatAB.getChatId();
        mockMvc.perform(delete("/api/chats/{chatId}", deletedChatId))
                .andExpect(status().isNoContent());

        String newChatId = objectMapper.readTree(mockMvc.perform(
                        post("/api/chats/user/{user2Id}", userB.getUserId()))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString()).get("chatId").asText();

        assertNotEquals(deletedChatId.toString(), newChatId);
        assertEquals(1, chatRepository.count());
    }

    @Test
    void createChatIfNotExists_concurrentDoubleCreate_createsOneChat() throws Exception {
        CountDownLatch start = new CountDownLatch(1);
        CountDownLatch done = new CountDownLatch(2);
        AtomicInteger created = new AtomicInteger();

        Runnable task = () -> {
            try {
                start.await(30, TimeUnit.SECONDS);
                authAs(userA);
                int status = mockMvc.perform(post("/api/chats/user/{user2Id}", userC.getUserId()))
                        .andReturn().getResponse().getStatus();
                if (status == 201) {
                    created.incrementAndGet();
                }
            } catch (Exception ignored) {
                // Assertions below verify the externally visible result.
            } finally {
                done.countDown();
            }
        };

        Thread first = new Thread(task);
        Thread second = new Thread(task);
        first.start();
        second.start();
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

        assertEquals(1, chatRows);
        assertEquals(2, created.get());
    }
}
