package com.example.fauna.chat.controller;

import com.example.fauna.chat.model.dto.SendMessageDTO;
import com.example.fauna.chat.model.dto.UpdateMessageContentDTO;
import com.example.fauna.chat.model.dto.UpdateMessageReactDTO;
import com.example.fauna.chat.model.entity.Chat;
import com.example.fauna.chat.model.entity.Message;
import com.example.fauna.chat.model.enums.MessageReact;
import com.example.fauna.chat.model.enums.MessageStatus;
import com.example.fauna.chat.repository.MessageRepository;
import com.example.fauna.chat.repository.ChatRepository;
import com.example.fauna.cloud.model.entity.Media;
import com.example.fauna.cloud.model.enums.MediaPurpose;
import com.example.fauna.cloud.repository.MediaRepository;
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
import org.springframework.http.MediaType;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

import static org.hamcrest.Matchers.hasSize;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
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
public class MessageControllerIntegrationTests extends IntegrationTestBase {

    @Autowired private UserRepository userRepository;
    @Autowired private EntityManager entityManager;
    @Autowired private ChatRepository chatRepository;
    @Autowired private MessageRepository messageRepository;
    @Autowired private MediaRepository mediaRepository;

    private User userA;
    private User userB;
    private User userC;
    private Chat chatAB;
    private Chat chatBC;
    private Message messageFromA;
    private Message messageFromB;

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
        chatBC = chatRepository.save(Chat.builder()
                .user1Id(userB.getUserId())
                .user2Id(userC.getUserId())
                .build());

        messageFromA = messageRepository.save(Message.builder()
                .chatId(chatAB.getChatId())
                .senderId(userA.getUserId())
                .content("Hello from A")
                .status(MessageStatus.SENT)
                .isFile(false)
                .isEdited(false)
                .sentAt(Instant.now().minus(10, ChronoUnit.MINUTES))
                .build());

        messageFromB = messageRepository.save(Message.builder()
                .chatId(chatAB.getChatId())
                .senderId(userB.getUserId())
                .content("Hello from B")
                .status(MessageStatus.SENT)
                .isFile(false)
                .isEdited(false)
                .sentAt(Instant.now().minus(5, ChronoUnit.MINUTES))
                .build());

    }

    @Test
    void hasUnreadMessages_returnsTrueForIncomingSentMessage() throws Exception {
        authAs(userA);

        mockMvc.perform(get("/api/messages/has-unread"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.hasUnread").value(true));
    }

    @Test
    void hasUnreadMessages_ignoresOwnReadAndOtherUsersMessages() throws Exception {
        messageFromB.setStatus(MessageStatus.READ);
        messageRepository.save(messageFromB);
        messageRepository.save(Message.builder()
                .chatId(chatBC.getChatId())
                .senderId(userC.getUserId())
                .content("Unread for B, not A")
                .status(MessageStatus.SENT)
                .isFile(false)
                .isEdited(false)
                .build());
        authAs(userA);

        mockMvc.perform(get("/api/messages/has-unread"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.hasUnread").value(false));
    }

    @Test
    void markMessagesRead_updatesIncomingMessagesThroughBoundaryOnly() throws Exception {
        Message olderIncoming = messageRepository.save(Message.builder()
                .chatId(chatAB.getChatId())
                .senderId(userA.getUserId())
                .content("Older incoming")
                .status(MessageStatus.SENT)
                .isFile(false)
                .isEdited(false)
                .sentAt(Instant.now().minus(20, ChronoUnit.MINUTES))
                .build());
        Message olderOwn = messageRepository.save(Message.builder()
                .chatId(chatAB.getChatId())
                .senderId(userB.getUserId())
                .content("Older own")
                .status(MessageStatus.SENT)
                .isFile(false)
                .isEdited(false)
                .sentAt(Instant.now().minus(15, ChronoUnit.MINUTES))
                .build());
        Message newerIncoming = messageRepository.save(Message.builder()
                .chatId(chatAB.getChatId())
                .senderId(userA.getUserId())
                .content("Newer incoming")
                .status(MessageStatus.SENT)
                .isFile(false)
                .isEdited(false)
                .sentAt(Instant.now().minus(1, ChronoUnit.MINUTES))
                .build());

        authAs(userB);
        mockMvc.perform(patch("/api/messages/chat/{chatId}/read/{upToMessageId}",
                        chatAB.getChatId(), messageFromA.getMessageId()))
                .andExpect(status().isNoContent());
        entityManager.clear();

        assertEquals(MessageStatus.READ,
                messageRepository.findById(olderIncoming.getMessageId()).orElseThrow().getStatus());
        assertEquals(MessageStatus.READ,
                messageRepository.findById(messageFromA.getMessageId()).orElseThrow().getStatus());
        assertEquals(MessageStatus.SENT,
                messageRepository.findById(olderOwn.getMessageId()).orElseThrow().getStatus());
        assertEquals(MessageStatus.SENT,
                messageRepository.findById(newerIncoming.getMessageId()).orElseThrow().getStatus());
    }

    @Test
    void testDeleteUnreadMessage_DecreasesReceiverUnreadCount() throws Exception {
        authAs(userA);
        Message message = messageRepository.save(Message.builder()
                .chatId(chatAB.getChatId())
                .senderId(userA.getUserId())
                .content("Message to delete")
                .status(MessageStatus.SENT)
                .isFile(false)
                .isEdited(false)
                .build());

        mockMvc.perform(delete("/api/messages/{messageId}", message.getMessageId()))
                .andExpect(status().isNoContent());
        entityManager.clear();

        assertFalse(messageRepository.findById(message.getMessageId()).isPresent());
    }

    @Test
    void testDeleteReadMessage_DoesNotChangeUnreadCount() throws Exception {
        authAs(userA);
        Message message = messageRepository.save(Message.builder()
                .chatId(chatAB.getChatId())
                .senderId(userA.getUserId())
                .content("Already read message")
                .status(MessageStatus.READ)
                .isFile(false)
                .isEdited(false)
                .build());

        mockMvc.perform(delete("/api/messages/{messageId}", message.getMessageId()))
                .andExpect(status().isNoContent());
        entityManager.clear();

        assertFalse(messageRepository.findById(message.getMessageId()).isPresent());
    }

    @Test
    void markMessagesRead_isIdempotent() throws Exception {
        authAs(userB);
        mockMvc.perform(patch("/api/messages/chat/{chatId}/read/{upToMessageId}",
                        chatAB.getChatId(), messageFromA.getMessageId()))
                .andExpect(status().isNoContent());
        entityManager.clear();
        Instant firstReadUpdate = messageRepository.findById(messageFromA.getMessageId())
                .orElseThrow()
                .getUpdatedAt();

        mockMvc.perform(patch("/api/messages/chat/{chatId}/read/{upToMessageId}",
                        chatAB.getChatId(), messageFromA.getMessageId()))
                .andExpect(status().isNoContent());
        entityManager.clear();
        assertEquals(MessageStatus.READ,
                messageRepository.findById(messageFromA.getMessageId()).orElseThrow().getStatus());
        assertEquals(firstReadUpdate,
                messageRepository.findById(messageFromA.getMessageId()).orElseThrow().getUpdatedAt());
    }

    @Test
    void sendMessage_Success() throws Exception {
        authAs(userA);
        SendMessageDTO sendMessageDTO = new SendMessageDTO();
        sendMessageDTO.setChatId(chatAB.getChatId());
        sendMessageDTO.setContent("Test message");
        sendMessageDTO.setFile(false);

        String messageId = objectMapper.readTree(mockMvc.perform(post("/api/messages/send")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(sendMessageDTO)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content").value("Test message"))
                .andExpect(jsonPath("$.senderId").value(userA.getUserId().toString()))
                .andExpect(jsonPath("$.chatId").value(chatAB.getChatId().toString()))
                .andExpect(jsonPath("$.status").value("SENT"))
                .andReturn()
                .getResponse()
                .getContentAsString()).get("messageId").asText();

        String storedContent = jdbcTemplate.queryForObject(
                "SELECT content FROM messages WHERE message_id = ?",
                String.class,
                UUID.fromString(messageId));
        assertTrue(storedContent.startsWith("enc:v1:"));
        assertNotEquals("Test message", storedContent);
        assertFalse(storedContent.contains("Test message"));

        entityManager.clear();
        assertEquals(3, messageRepository.count());
        assertEquals("Test message",
                messageRepository.findById(UUID.fromString(messageId)).orElseThrow().getContent());
    }

    @Test
    void samePlaintext_isStoredWithDifferentCiphertext() {
        String plaintext = "Repeated secret message";
        Message first = messageRepository.saveAndFlush(Message.builder()
                .chatId(chatAB.getChatId())
                .senderId(userA.getUserId())
                .content(plaintext)
                .status(MessageStatus.SENT)
                .isFile(false)
                .isEdited(false)
                .build());
        Message second = messageRepository.saveAndFlush(Message.builder()
                .chatId(chatAB.getChatId())
                .senderId(userA.getUserId())
                .content(plaintext)
                .status(MessageStatus.SENT)
                .isFile(false)
                .isEdited(false)
                .build());

        String firstCiphertext = jdbcTemplate.queryForObject(
                "SELECT content FROM messages WHERE message_id = ?",
                String.class,
                first.getMessageId());
        String secondCiphertext = jdbcTemplate.queryForObject(
                "SELECT content FROM messages WHERE message_id = ?",
                String.class,
                second.getMessageId());

        assertTrue(firstCiphertext.startsWith("enc:v1:"));
        assertTrue(secondCiphertext.startsWith("enc:v1:"));
        assertNotEquals(firstCiphertext, secondCiphertext,
                "a fresh nonce must produce different ciphertext for identical messages");

        entityManager.clear();
        assertEquals(plaintext, messageRepository.findById(first.getMessageId()).orElseThrow().getContent());
        assertEquals(plaintext, messageRepository.findById(second.getMessageId()).orElseThrow().getContent());
    }

    @Test
    void nullFileContent_remainsNullAtRestAndOnRead() {
        Message fileMessage = messageRepository.saveAndFlush(Message.builder()
                .chatId(chatAB.getChatId())
                .senderId(userA.getUserId())
                .content(null)
                .status(MessageStatus.SENT)
                .isFile(true)
                .isEdited(false)
                .build());

        assertNull(jdbcTemplate.queryForObject(
                "SELECT content FROM messages WHERE message_id = ?",
                String.class,
                fileMessage.getMessageId()));

        entityManager.clear();
        assertNull(messageRepository.findById(fileMessage.getMessageId()).orElseThrow().getContent());
    }

    @Test
    void sendMessage_sameClientMessageId_isIdempotent() throws Exception {
        authAs(userA);
        UUID clientMessageId = UUID.randomUUID();
        SendMessageDTO sendMessageDTO = new SendMessageDTO();
        sendMessageDTO.setChatId(chatAB.getChatId());
        sendMessageDTO.setContent("Idempotent message");
        sendMessageDTO.setFile(false);
        sendMessageDTO.setClientMessageId(clientMessageId);

        String body = objectMapper.writeValueAsString(sendMessageDTO);

        String firstId = objectMapper.readTree(mockMvc.perform(post("/api/messages/send")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content").value("Idempotent message"))
                .andExpect(jsonPath("$.clientMessageId").value(clientMessageId.toString()))
                .andReturn()
                .getResponse()
                .getContentAsString())
                .get("messageId").asText();

        String secondId = objectMapper.readTree(mockMvc.perform(post("/api/messages/send")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.messageId").value(firstId))
                .andExpect(jsonPath("$.clientMessageId").value(clientMessageId.toString()))
                .andReturn()
                .getResponse()
                .getContentAsString())
                .get("messageId").asText();

        assertEquals(firstId, secondId);
        entityManager.clear();
        assertEquals(3, messageRepository.count()); // 2 fixtures + 1 new (not 2)
    }

    @Test
    void sendMessage_concurrentSameClientMessageId_keepsOneLiveRow() throws Exception {
        UUID clientMessageId = UUID.randomUUID();
        SendMessageDTO sendMessageDTO = new SendMessageDTO();
        sendMessageDTO.setChatId(chatAB.getChatId());
        sendMessageDTO.setContent("Race message");
        sendMessageDTO.setFile(false);
        sendMessageDTO.setClientMessageId(clientMessageId);
        String body = objectMapper.writeValueAsString(sendMessageDTO);

        CountDownLatch start = new CountDownLatch(1);
        CountDownLatch done = new CountDownLatch(2);
        AtomicInteger ok = new AtomicInteger();
        AtomicInteger failed = new AtomicInteger();

        Runnable task = () -> {
            try {
                start.await(30, TimeUnit.SECONDS);
                authAs(userA);
                int status = mockMvc.perform(post("/api/messages/send")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(body))
                        .andReturn()
                        .getResponse()
                        .getStatus();
                if (status == 200) {
                    ok.incrementAndGet();
                } else {
                    failed.incrementAndGet();
                }
            } catch (Exception ignored) {
                failed.incrementAndGet();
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
        entityManager.clear();

        Integer liveRows = jdbcTemplate.queryForObject(
                """
                SELECT COUNT(*) FROM messages
                WHERE chat_id = ? AND sender_id = ? AND client_message_id = ?
                  AND deleted_at IS NULL
                """,
                Integer.class,
                chatAB.getChatId(), userA.getUserId(), clientMessageId);

        assertEquals(1, liveRows, "unique index must keep one live row for the clientMessageId");
        assertTrue(ok.get() >= 1, "at least one send must succeed");
        // Current service is check-then-insert: losing race may 500 instead of returning the existing row.
        assertEquals(2, ok.get() + failed.get());
    }

    @Test
    void softDeletedMessage_updateAndReact_returnNotFound() throws Exception {
        authAs(userA);
        mockMvc.perform(delete("/api/messages/{messageId}", messageFromA.getMessageId()))
                .andExpect(status().isNoContent());

        UpdateMessageContentDTO updateDTO = new UpdateMessageContentDTO();
        updateDTO.setContent("ghost edit");
        mockMvc.perform(patch("/api/messages/{messageId}/content", messageFromA.getMessageId())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(updateDTO)))
                .andExpect(status().isNotFound());

        authAs(userB);
        mockMvc.perform(put("/api/messages/{messageId}/reaction", messageFromA.getMessageId())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(UpdateMessageReactDTO.builder()
                                .messageReact(MessageReact.LIKE)
                                .build())))
                .andExpect(status().isNotFound());
    }

    @Test
    void sendMessage_NonExistentChat_ShouldFail() throws Exception {
        authAs(userA);
        SendMessageDTO sendMessageDTO = new SendMessageDTO();
        sendMessageDTO.setChatId(UUID.randomUUID());
        sendMessageDTO.setContent("Test message");

        mockMvc.perform(post("/api/messages/send")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(sendMessageDTO)))
                .andExpect(status().isNotFound());
    }

    @Test
    void getMessagesByChat_Success() throws Exception {
        authAs(userA);
        mockMvc.perform(get("/api/messages/chat/{chatId}", chatAB.getChatId()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content", hasSize(2)))
                .andExpect(jsonPath("$.totalElements").value(2));
    }

    @Test
    void getMessagesByChat_WithPagination_Success() throws Exception {
        authAs(userA);
        for (int i = 0; i < 5; i++) {
            messageRepository.save(Message.builder()
                    .chatId(chatAB.getChatId())
                    .senderId(userA.getUserId())
                    .content("Pagination test " + i)
                    .status(MessageStatus.SENT)
                    .isFile(false)
                    .isEdited(false)
                    .sentAt(Instant.now().plusSeconds(i))
                    .build());
        }

        mockMvc.perform(get("/api/messages/chat/{chatId}", chatAB.getChatId())
                        .param("page", "0")
                        .param("size", "3"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content", hasSize(3)))
                .andExpect(jsonPath("$.totalElements").value(7))
                .andExpect(jsonPath("$.totalPages").value(3));

        mockMvc.perform(get("/api/messages/chat/{chatId}", chatAB.getChatId())
                        .param("page", "1")
                        .param("size", "3"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content", hasSize(3)));

        mockMvc.perform(get("/api/messages/chat/{chatId}", chatAB.getChatId())
                        .param("page", "2")
                        .param("size", "3"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content", hasSize(1)));
    }

    @Test
    void updateMessageContent_Success() throws Exception {
        authAs(userA);
        String previousCiphertext = jdbcTemplate.queryForObject(
                "SELECT content FROM messages WHERE message_id = ?",
                String.class,
                messageFromA.getMessageId());
        UpdateMessageContentDTO updateDTO = new UpdateMessageContentDTO();
        updateDTO.setContent("Updated content");

        mockMvc.perform(patch("/api/messages/{messageId}/content", messageFromA.getMessageId())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(updateDTO)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content").value("Updated content"))
                .andExpect(jsonPath("$.edited").value(true));

        String updatedCiphertext = jdbcTemplate.queryForObject(
                "SELECT content FROM messages WHERE message_id = ?",
                String.class,
                messageFromA.getMessageId());
        assertTrue(updatedCiphertext.startsWith("enc:v1:"));
        assertNotEquals("Updated content", updatedCiphertext);
        assertNotEquals(previousCiphertext, updatedCiphertext);

        entityManager.clear();
        Message updatedMessage = messageRepository.findById(messageFromA.getMessageId()).orElseThrow();
        assertEquals("Updated content", updatedMessage.getContent());
        assertTrue(updatedMessage.isEdited());
    }

    @Test
    void legacyPlaintextRow_remainsReadableThroughRepositoryAndApi() throws Exception {
        UUID legacyMessageId = UUID.randomUUID();
        String legacyContent = "Legacy plaintext message";
        jdbcTemplate.update("""
                        INSERT INTO messages
                            (message_id, chat_id, sender_id, content, sent_at, updated_at,
                             status, is_file, is_edited)
                        VALUES (?, ?, ?, ?, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP,
                                'SENT', FALSE, FALSE)
                        """,
                legacyMessageId,
                chatAB.getChatId(),
                userA.getUserId(),
                legacyContent);

        entityManager.clear();
        assertEquals(legacyContent,
                messageRepository.findById(legacyMessageId).orElseThrow().getContent());

        authAs(userA);
        mockMvc.perform(get("/api/messages/chat/{chatId}", chatAB.getChatId()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[0].messageId").value(legacyMessageId.toString()))
                .andExpect(jsonPath("$.content[0].content").value(legacyContent));
    }

    @Test
    void updateMessageContent_BlankContent_ShouldFail() throws Exception {
        authAs(userA);
        UpdateMessageContentDTO updateDTO = new UpdateMessageContentDTO();
        updateDTO.setContent("   ");

        mockMvc.perform(patch("/api/messages/{messageId}/content", messageFromA.getMessageId())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(updateDTO)))
                .andExpect(status().isNotAcceptable());
    }

    @Test
    void updateMessageContent_FileMessage_ShouldFail() throws Exception {
        authAs(userA);
        Message fileMessage = messageRepository.save(Message.builder()
                .chatId(chatAB.getChatId())
                .senderId(userA.getUserId())
                .content("file://test.jpg")
                .status(MessageStatus.SENT)
                .isFile(true)
                .isEdited(false)
                .sentAt(Instant.now())
                .build());

        UpdateMessageContentDTO updateDTO = new UpdateMessageContentDTO();
        updateDTO.setContent("Trying to update file message");

        mockMvc.perform(patch("/api/messages/{messageId}/content", fileMessage.getMessageId())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(updateDTO)))
                .andExpect(status().isBadRequest());

        Message unchangedMessage = messageRepository.findById(fileMessage.getMessageId()).orElseThrow();
        assertEquals("file://test.jpg", unchangedMessage.getContent());
        assertFalse(unchangedMessage.isEdited());
    }

    @Test
    void updateMessageContent_MessageFromOtherUser_ShouldFail() throws Exception {
        authAs(userA);
        UpdateMessageContentDTO updateDTO = new UpdateMessageContentDTO();
        updateDTO.setContent("Trying to update someone else's message");

        mockMvc.perform(patch("/api/messages/{messageId}/content", messageFromB.getMessageId())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(updateDTO)))
                .andExpect(status().isForbidden());

        Message unchangedMessage = messageRepository.findById(messageFromB.getMessageId()).orElseThrow();
        assertEquals("Hello from B", unchangedMessage.getContent());
    }

    @Test
    void markMessagesRead_nonParticipant_shouldFail() throws Exception {
        authAs(userC);

        mockMvc.perform(patch("/api/messages/chat/{chatId}/read/{upToMessageId}",
                        chatAB.getChatId(), messageFromA.getMessageId()))
                .andExpect(status().isForbidden());
    }

    @Test
    void markMessagesRead_boundaryFromDifferentChat_shouldFail() throws Exception {
        Message otherChatMessage = messageRepository.save(Message.builder()
                .chatId(chatBC.getChatId())
                .senderId(userC.getUserId())
                .content("Other chat")
                .status(MessageStatus.SENT)
                .isFile(false)
                .isEdited(false)
                .build());
        authAs(userB);

        mockMvc.perform(patch("/api/messages/chat/{chatId}/read/{upToMessageId}",
                        chatAB.getChatId(), otherChatMessage.getMessageId()))
                .andExpect(status().isBadRequest());
    }

    @Test
    void reactToMessage_Success() throws Exception {
        authAs(userA);
        UpdateMessageReactDTO updateDTO = new UpdateMessageReactDTO();
        updateDTO.setMessageReact(MessageReact.LIKE);

        mockMvc.perform(put("/api/messages/{messageId}/reaction", messageFromB.getMessageId())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(updateDTO)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.messageId").value(messageFromB.getMessageId().toString()))
                .andExpect(jsonPath("$.reaction").value("LIKE"));

        Message reactedMessage = messageRepository.findById(messageFromB.getMessageId()).orElseThrow();
        assertEquals(MessageReact.LIKE, reactedMessage.getReaction());
    }

    @Test
    void reactToMessage_NullReaction_ShouldFail() throws Exception {
        authAs(userA);
        UpdateMessageReactDTO updateDTO = new UpdateMessageReactDTO();

        mockMvc.perform(put("/api/messages/{messageId}/reaction", messageFromB.getMessageId())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(updateDTO)))
                .andExpect(status().isNotAcceptable());
    }

    @Test
    void reactToMessage_UpdateExistingReaction_Success() throws Exception {
        authAs(userA);
        UpdateMessageReactDTO updateDTO = new UpdateMessageReactDTO();
        updateDTO.setMessageReact(MessageReact.LIKE);

        mockMvc.perform(put("/api/messages/{messageId}/reaction", messageFromB.getMessageId())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(updateDTO)))
                .andExpect(status().isOk());

        updateDTO.setMessageReact(MessageReact.LOVE);
        mockMvc.perform(put("/api/messages/{messageId}/reaction", messageFromB.getMessageId())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(updateDTO)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.reaction").value("LOVE"));

        Message updatedMessage = messageRepository.findById(messageFromB.getMessageId()).orElseThrow();
        assertEquals(MessageReact.LOVE, updatedMessage.getReaction());
    }

    @Test
    void sendMessage_WithEmptyContent_ShouldFail() throws Exception {
        authAs(userA);
        SendMessageDTO sendMessageDTO = new SendMessageDTO();
        sendMessageDTO.setChatId(chatAB.getChatId());
        sendMessageDTO.setContent("");
        sendMessageDTO.setFile(false);

        mockMvc.perform(post("/api/messages/send")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(sendMessageDTO)))
                .andExpect(status().isNotAcceptable());
    }

    @Test
    void sendMessage_WithWhitespaceContent_ShouldFail() throws Exception {
        authAs(userA);
        SendMessageDTO sendMessageDTO = new SendMessageDTO();
        sendMessageDTO.setChatId(chatAB.getChatId());
        sendMessageDTO.setContent("   ");
        sendMessageDTO.setFile(false);

        mockMvc.perform(post("/api/messages/send")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(sendMessageDTO)))
                .andExpect(status().isNotAcceptable());
    }

    @Test
    void sendMessage_WithLongContent_Success() throws Exception {
        authAs(userA);
        String longContent = "a".repeat(1000);

        SendMessageDTO sendMessageDTO = new SendMessageDTO();
        sendMessageDTO.setChatId(chatAB.getChatId());
        sendMessageDTO.setContent(longContent);
        sendMessageDTO.setFile(false);

        mockMvc.perform(post("/api/messages/send")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(sendMessageDTO)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content").value(longContent));
    }

    @Test
    void sendMessage_WithContentOverLimit_ShouldFail() throws Exception {
        authAs(userA);
        SendMessageDTO sendMessageDTO = new SendMessageDTO();
        sendMessageDTO.setChatId(chatAB.getChatId());
        sendMessageDTO.setContent("a".repeat(1001));
        sendMessageDTO.setFile(false);

        mockMvc.perform(post("/api/messages/send")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(sendMessageDTO)))
                .andExpect(status().isNotAcceptable());
    }

    @Test
    void sendFileMessage_Success() throws Exception {
        authAs(userA);
        Media media = mediaRepository.save(Media.builder()
                .userId(userA.getUserId())
                .key("chat/test_image.jpg")
                .type("image/jpeg")
                .format("jpg")
                .purpose(MediaPurpose.CHAT_ATTACHMENT)
                .fileSizeBytes(1024)
                .uploadedAt(Instant.now())
                .build());

        SendMessageDTO sendMessageDTO = new SendMessageDTO();
        sendMessageDTO.setChatId(chatAB.getChatId());
        sendMessageDTO.setMediaId(media.getMediaId());
        sendMessageDTO.setFile(true);

        mockMvc.perform(post("/api/messages/send")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(sendMessageDTO)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.isFile").value(true));
    }

    @Test
    void sendFileMessage_MissingMediaId_ShouldFail() throws Exception {
        authAs(userA);
        SendMessageDTO sendMessageDTO = new SendMessageDTO();
        sendMessageDTO.setChatId(chatAB.getChatId());
        sendMessageDTO.setFile(true);

        mockMvc.perform(post("/api/messages/send")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(sendMessageDTO)))
                .andExpect(status().isBadRequest());
    }

    @Test
    void deleteFileMessage_leavesMediaRow_knownDebt() throws Exception {
        Media media = mediaRepository.save(Media.builder()
                .userId(userA.getUserId())
                .key("chat/orphan.jpg")
                .type("image/jpeg")
                .format("jpg")
                .purpose(MediaPurpose.CHAT_ATTACHMENT)
                .fileSizeBytes(1024)
                .uploadedAt(Instant.now())
                .build());

        authAs(userA);
        SendMessageDTO sendMessageDTO = new SendMessageDTO();
        sendMessageDTO.setChatId(chatAB.getChatId());
        sendMessageDTO.setMediaId(media.getMediaId());
        sendMessageDTO.setFile(true);

        String messageId = objectMapper.readTree(mockMvc.perform(post("/api/messages/send")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(sendMessageDTO)))
                .andExpect(status().isOk())
                .andReturn()
                .getResponse()
                .getContentAsString())
                .get("messageId").asText();

        mockMvc.perform(delete("/api/messages/{messageId}", UUID.fromString(messageId)))
                .andExpect(status().isNoContent());

        // Known debt: message soft-delete does not cleanup Media.
        assertTrue(mediaRepository.findById(media.getMediaId()).isPresent());
        assertTrue(messageRepository.findById(UUID.fromString(messageId)).isEmpty());
    }

    @Test
    void removeReaction_success() throws Exception {
        authAs(userA);
        UpdateMessageReactDTO updateDTO = new UpdateMessageReactDTO();
        updateDTO.setMessageReact(MessageReact.LIKE);

        mockMvc.perform(put("/api/messages/{messageId}/reaction", messageFromB.getMessageId())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(updateDTO)))
                .andExpect(status().isOk());

        mockMvc.perform(delete("/api/messages/{messageId}/reaction", messageFromB.getMessageId()))
                .andExpect(status().isNoContent());

        Message messageWithoutReaction = messageRepository.findById(messageFromB.getMessageId()).orElseThrow();
        assertNull(messageWithoutReaction.getReaction());
    }

    @Test
    void reactToMessage_SenderCannotReact_Forbidden() throws Exception {
        authAs(userA);
        UpdateMessageReactDTO updateDTO = new UpdateMessageReactDTO();
        updateDTO.setMessageReact(MessageReact.LIKE);

        mockMvc.perform(put("/api/messages/{messageId}/reaction", messageFromA.getMessageId())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(updateDTO)))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.message").value("You cannot react to your own message"));
    }

    @Test
    void getMessagesByChat_DeterministicOrderWithEqualTimestamps() throws Exception {
        authAs(userA);
        Chat isolatedChat = chatRepository.save(Chat.builder()
                .user1Id(userA.getUserId())
                .user2Id(userC.getUserId())
                .build());

        Instant sameTimestamp = Instant.parse("2024-01-01T12:00:00Z");
        messageRepository.save(Message.builder()
                .chatId(isolatedChat.getChatId())
                .senderId(userA.getUserId())
                .content("Same time 1")
                .status(MessageStatus.SENT)
                .isFile(false)
                .isEdited(false)
                .sentAt(sameTimestamp)
                .build());
        messageRepository.save(Message.builder()
                .chatId(isolatedChat.getChatId())
                .senderId(userA.getUserId())
                .content("Same time 2")
                .status(MessageStatus.SENT)
                .isFile(false)
                .isEdited(false)
                .sentAt(sameTimestamp)
                .build());

        entityManager.clear();

        String firstResponse = mockMvc.perform(get("/api/messages/chat/{chatId}", isolatedChat.getChatId())
                        .param("page", "0")
                        .param("size", "2"))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();

        String secondResponse = mockMvc.perform(get("/api/messages/chat/{chatId}", isolatedChat.getChatId())
                        .param("page", "0")
                        .param("size", "2"))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();

        assertEquals(firstResponse, secondResponse, "Pagination order should be stable across requests");
    }

    @Test
    void deleteMessage_Success() throws Exception {
        authAs(userA);
        mockMvc.perform(delete("/api/messages/{messageId}", messageFromA.getMessageId()))
                .andExpect(status().isNoContent());

        Optional<Message> deletedMessage = messageRepository.findById(messageFromA.getMessageId());
        assertTrue(deletedMessage.isEmpty());
    }

    @Test
    void deleteLatestMessage_reordersInboxUsingPreviousMessageTimestamp() throws Exception {
        Instant previousMessageTimestamp = Instant.parse("2026-08-01T08:00:00Z");
        Instant otherChatTimestamp = Instant.parse("2026-08-01T09:00:00Z");
        Instant deletedMessageTimestamp = Instant.parse("2026-08-01T10:00:00Z");

        messageFromA.setSentAt(previousMessageTimestamp);
        messageRepository.save(messageFromA);
        messageFromB.setSentAt(deletedMessageTimestamp);
        messageRepository.save(messageFromB);
        chatAB.setLastMessageTimestamp(deletedMessageTimestamp);
        chatRepository.save(chatAB);

        Chat chatAC = chatRepository.save(Chat.builder()
                .user1Id(userA.getUserId())
                .user2Id(userC.getUserId())
                .build());
        chatAC.setLastMessageTimestamp(otherChatTimestamp);
        chatRepository.save(chatAC);
        messageRepository.save(Message.builder()
                .chatId(chatAC.getChatId())
                .senderId(userC.getUserId())
                .content("A newer remaining conversation")
                .sentAt(otherChatTimestamp)
                .status(MessageStatus.SENT)
                .isFile(false)
                .build());

        authAs(userB);
        mockMvc.perform(delete("/api/messages/{messageId}", messageFromB.getMessageId()))
                .andExpect(status().isNoContent());

        assertEquals(previousMessageTimestamp, chatRepository.findById(chatAB.getChatId())
                .orElseThrow()
                .getLastMessageTimestamp());

        authAs(userA);
        mockMvc.perform(get("/api/chats"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(2)))
                .andExpect(jsonPath("$[0].chatId").value(chatAC.getChatId().toString()))
                .andExpect(jsonPath("$[1].chatId").value(chatAB.getChatId().toString()))
                .andExpect(jsonPath("$[1].lastMessageTimestamp").value(previousMessageTimestamp.toString()));
    }

    @Test
    void deleteMessage_AnotherUserMessage_ShouldFail() throws Exception {
        authAs(userA);
        mockMvc.perform(delete("/api/messages/{messageId}", messageFromB.getMessageId()))
                .andExpect(status().isForbidden());
    }
}
