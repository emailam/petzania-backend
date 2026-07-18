package com.example.fauna.chat.controller;

import com.example.fauna.chat.model.dto.SendMessageDTO;
import com.example.fauna.chat.model.dto.UnreadCountUpdateDTO;
import com.example.fauna.chat.model.dto.UpdateMessageContentDTO;
import com.example.fauna.chat.model.dto.UpdateMessageReactDTO;
import com.example.fauna.chat.model.dto.UpdateMessageStatusDTO;
import com.example.fauna.chat.model.entity.Chat;
import com.example.fauna.chat.model.entity.Message;
import com.example.fauna.chat.model.entity.MessageReaction;
import com.example.fauna.chat.model.entity.UserChat;
import com.example.fauna.chat.model.enums.MessageReact;
import com.example.fauna.chat.model.enums.MessageStatus;
import com.example.fauna.chat.repository.MessageReactionRepository;
import com.example.fauna.chat.repository.MessageRepository;
import com.example.fauna.chat.repository.ChatRepository;
import com.example.fauna.chat.repository.UserChatRepository;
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
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;
import org.springframework.http.MediaType;
import org.springframework.messaging.simp.SimpMessagingTemplate;
import org.springframework.messaging.support.AbstractMessageChannel;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.hamcrest.Matchers.hasSize;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@AutoConfigureMockMvc(addFilters = false)
public class MessageControllerIntegrationTests extends IntegrationTestBase {

    public static class TestSimpMessagingTemplate extends SimpMessagingTemplate {
        private final List<String> sentDestinations = new ArrayList<>();
        private final List<Object> sentPayloads = new ArrayList<>();

        public TestSimpMessagingTemplate() {
            super(new AbstractMessageChannel() {
                @Override
                protected boolean sendInternal(org.springframework.messaging.Message<?> message, long timeout) {
                    return true;
                }
            });
        }

        @Override
        public void convertAndSend(String destination, Object payload) {
            sentDestinations.add(destination);
            sentPayloads.add(payload);
        }

        public List<String> getSentDestinations() {
            return sentDestinations;
        }

        public List<Object> getSentPayloads() {
            return sentPayloads;
        }

        public void reset() {
            sentDestinations.clear();
            sentPayloads.clear();
        }
    }

    @TestConfiguration
    static class TestConfig {
        @Bean
        @Primary
        public SimpMessagingTemplate testSimpMessagingTemplate() {
            return new TestSimpMessagingTemplate();
        }
    }

    @Autowired private SimpMessagingTemplate messagingTemplate;
    @Autowired private UserRepository userRepository;
    @Autowired private EntityManager entityManager;
    @Autowired private ChatRepository chatRepository;
    @Autowired private UserChatRepository userChatRepository;
    @Autowired private MessageRepository messageRepository;
    @Autowired private MessageReactionRepository messageReactionRepository;
    @Autowired private MediaRepository mediaRepository;

    private User userA;
    private User userB;
    private User userC;
    private Chat chatAB;
    private Chat chatBC;
    private UserChat userAChatAB;
    private UserChat userBChatAB;
    private UserChat userBChatBC;
    private Message messageFromA;
    private Message messageFromB;
    private Message replyMessage;

    private TestSimpMessagingTemplate testTemplate() {
        return (TestSimpMessagingTemplate) messagingTemplate;
    }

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

        userAChatAB = userChatRepository.save(TestDataUtil.userChat(chatAB.getChatId(), userA.getUserId()));
        userBChatAB = userChatRepository.save(TestDataUtil.userChat(chatAB.getChatId(), userB.getUserId()));
        userBChatBC = userChatRepository.save(TestDataUtil.userChat(chatBC.getChatId(), userB.getUserId()));
        userChatRepository.save(TestDataUtil.userChat(chatBC.getChatId(), userC.getUserId()));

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

        replyMessage = messageRepository.save(Message.builder()
                .chatId(chatAB.getChatId())
                .senderId(userA.getUserId())
                .content("This is a reply")
                .replyToId(messageFromB.getMessageId())
                .status(MessageStatus.SENT)
                .isFile(false)
                .isEdited(false)
                .sentAt(Instant.now())
                .build());

        testTemplate().reset();
    }

    @Test
    void testDeleteUserChat_WithUnreadMessages_UpdatesTotalUnreadCount() throws Exception {
        Chat chatAC = chatRepository.save(Chat.builder()
                .user1Id(userA.getUserId())
                .user2Id(userC.getUserId())
                .build());
        UserChat userAChatAC = userChatRepository.save(TestDataUtil.userChat(chatAC.getChatId(), userA.getUserId()));
        userChatRepository.save(TestDataUtil.userChat(chatAC.getChatId(), userC.getUserId()));

        testTemplate().reset();

        authAs(userB);
        for (int i = 1; i <= 3; i++) {
            SendMessageDTO msg = new SendMessageDTO();
            msg.setChatId(chatAB.getChatId());
            msg.setContent("Message from B " + i);
            msg.setFile(false);
            mockMvc.perform(post("/api/messages/send")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(objectMapper.writeValueAsString(msg)))
                    .andExpect(status().isOk());
        }
        entityManager.clear();

        List<String> destinations = testTemplate().getSentDestinations();
        List<Object> payloads = testTemplate().getSentPayloads();
        assertTrue(destinations.contains("/topic/" + userA.getUserId() + "/unread-count"));
        int index = destinations.lastIndexOf("/topic/" + userA.getUserId() + "/unread-count");
        UnreadCountUpdateDTO unreadCountUpdateDTO = (UnreadCountUpdateDTO) payloads.get(index);
        assertEquals(3L, unreadCountUpdateDTO.getTotalUnreadCount());
        assertEquals(3, unreadCountUpdateDTO.getUserChatUnreadCount());
        assertEquals(userAChatAB.getUserChatId(), unreadCountUpdateDTO.getUserChatId());

        authAs(userC);
        for (int i = 1; i <= 2; i++) {
            SendMessageDTO msg = new SendMessageDTO();
            msg.setChatId(chatAC.getChatId());
            msg.setContent("Message from C " + i);
            msg.setFile(false);
            mockMvc.perform(post("/api/messages/send")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(objectMapper.writeValueAsString(msg)))
                    .andExpect(status().isOk());
        }
        entityManager.clear();

        destinations = testTemplate().getSentDestinations();
        payloads = testTemplate().getSentPayloads();
        index = destinations.lastIndexOf("/topic/" + userA.getUserId() + "/unread-count");
        unreadCountUpdateDTO = (UnreadCountUpdateDTO) payloads.get(index);
        assertEquals(5L, unreadCountUpdateDTO.getTotalUnreadCount());
        assertEquals(2, unreadCountUpdateDTO.getUserChatUnreadCount());
        assertEquals(userAChatAC.getUserChatId(), unreadCountUpdateDTO.getUserChatId());

        authAs(userA);
        mockMvc.perform(get("/api/messages/unread-count"))
                .andExpect(status().isOk())
                .andExpect(content().string("5"));

        userAChatAB = userChatRepository.findByChatIdAndUserId(chatAB.getChatId(), userA.getUserId()).orElseThrow();

        mockMvc.perform(delete("/api/chats/user/{userChatId}", userAChatAB.getUserChatId()))
                .andExpect(status().isNoContent());

        mockMvc.perform(get("/api/messages/unread-count"))
                .andExpect(status().isOk())
                .andExpect(content().string("2"));

        destinations = testTemplate().getSentDestinations();
        payloads = testTemplate().getSentPayloads();
        index = destinations.lastIndexOf("/topic/" + userA.getUserId() + "/unread-count");
        unreadCountUpdateDTO = (UnreadCountUpdateDTO) payloads.get(index);
        assertEquals(2L, unreadCountUpdateDTO.getTotalUnreadCount());
        assertEquals(0, unreadCountUpdateDTO.getUserChatUnreadCount());
        assertEquals(userAChatAB.getUserChatId(), unreadCountUpdateDTO.getUserChatId());

        assertFalse(userChatRepository.existsById(userAChatAB.getUserChatId()));

        UserChat remainingChat = userChatRepository.findByChatIdAndUserId(chatAC.getChatId(), userA.getUserId()).orElseThrow();
        assertEquals(2, remainingChat.getUnread());
    }

    @Test
    void testDeleteUserChat_WithNoUnreadMessages_NoUnreadCountNotification() throws Exception {
        testTemplate().reset();

        authAs(userA);
        mockMvc.perform(delete("/api/chats/user/{userChatId}", userAChatAB.getUserChatId()))
                .andExpect(status().isNoContent());

        assertFalse(testTemplate().getSentDestinations().contains("/topic/" + userA.getUserId() + "/unread-count"),
                "Should not send unread count notification when deleting chat with 0 unread messages");

        mockMvc.perform(get("/api/messages/unread-count"))
                .andExpect(status().isOk())
                .andExpect(content().string("0"));
    }

    @Test
    void testDeleteUserChat_OtherUserUnaffected() throws Exception {
        testTemplate().reset();

        authAs(userA);
        mockMvc.perform(post("/api/messages/send")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(SendMessageDTO.builder()
                                .chatId(chatAB.getChatId())
                                .content("From A to B")
                                .isFile(false)
                                .build())))
                .andExpect(status().isOk());
        entityManager.clear();

        List<String> destinations = testTemplate().getSentDestinations();
        List<Object> payloads = testTemplate().getSentPayloads();
        assertTrue(destinations.contains("/topic/" + userB.getUserId() + "/unread-count"));
        int index = destinations.lastIndexOf("/topic/" + userB.getUserId() + "/unread-count");
        UnreadCountUpdateDTO unreadCountUpdateDTO = (UnreadCountUpdateDTO) payloads.get(index);
        assertEquals(1L, unreadCountUpdateDTO.getTotalUnreadCount());
        assertEquals(1, unreadCountUpdateDTO.getUserChatUnreadCount());
        assertEquals(userBChatAB.getUserChatId(), unreadCountUpdateDTO.getUserChatId());

        authAs(userB);
        mockMvc.perform(post("/api/messages/send")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(SendMessageDTO.builder()
                                .chatId(chatAB.getChatId())
                                .content("From B to A")
                                .isFile(false)
                                .build())))
                .andExpect(status().isOk());
        entityManager.clear();

        destinations = testTemplate().getSentDestinations();
        payloads = testTemplate().getSentPayloads();
        index = destinations.lastIndexOf("/topic/" + userA.getUserId() + "/unread-count");
        unreadCountUpdateDTO = (UnreadCountUpdateDTO) payloads.get(index);
        assertEquals(1L, unreadCountUpdateDTO.getTotalUnreadCount());
        assertEquals(1, unreadCountUpdateDTO.getUserChatUnreadCount());
        assertEquals(userAChatAB.getUserChatId(), unreadCountUpdateDTO.getUserChatId());

        assertEquals(1, userChatRepository.findById(userAChatAB.getUserChatId()).orElseThrow().getUnread());
        assertEquals(1, userChatRepository.findById(userBChatAB.getUserChatId()).orElseThrow().getUnread());

        authAs(userA);
        mockMvc.perform(delete("/api/chats/user/{userChatId}", userAChatAB.getUserChatId()))
                .andExpect(status().isNoContent());
        entityManager.clear();

        destinations = testTemplate().getSentDestinations();
        payloads = testTemplate().getSentPayloads();
        index = destinations.lastIndexOf("/topic/" + userA.getUserId() + "/unread-count");
        unreadCountUpdateDTO = (UnreadCountUpdateDTO) payloads.get(index);
        assertEquals(0L, unreadCountUpdateDTO.getTotalUnreadCount());
        assertEquals(0, unreadCountUpdateDTO.getUserChatUnreadCount());
        assertEquals(userAChatAB.getUserChatId(), unreadCountUpdateDTO.getUserChatId());

        UserChat userBChat = userChatRepository.findById(userBChatAB.getUserChatId()).orElseThrow();
        assertEquals(1, userBChat.getUnread(), "UserB's unread count should remain unchanged");

        authAs(userB);
        mockMvc.perform(get("/api/messages/unread-count"))
                .andExpect(status().isOk())
                .andExpect(content().string("1"));
    }

    @Test
    void testSendMessage_IncreasesReceiverUnreadCount() throws Exception {
        authAs(userA);
        SendMessageDTO sendMessageDTO = new SendMessageDTO();
        sendMessageDTO.setChatId(chatAB.getChatId());
        sendMessageDTO.setContent("Hello B!");
        sendMessageDTO.setFile(false);

        testTemplate().reset();

        mockMvc.perform(post("/api/messages/send")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(sendMessageDTO)))
                .andExpect(status().isOk());
        entityManager.clear();

        List<String> destinations = testTemplate().getSentDestinations();
        List<Object> payloads = testTemplate().getSentPayloads();
        assertTrue(destinations.contains("/topic/" + userB.getUserId() + "/unread-count"));
        int index = destinations.lastIndexOf("/topic/" + userB.getUserId() + "/unread-count");
        UnreadCountUpdateDTO unreadCountUpdateDTO = (UnreadCountUpdateDTO) payloads.get(index);
        assertEquals(1L, unreadCountUpdateDTO.getTotalUnreadCount());
        assertEquals(1, unreadCountUpdateDTO.getUserChatUnreadCount());
        assertEquals(userBChatAB.getUserChatId(), unreadCountUpdateDTO.getUserChatId());

        UserChat updatedUserBChat = userChatRepository.findByChatIdAndUserId(chatAB.getChatId(), userB.getUserId()).orElseThrow();
        assertEquals(1, updatedUserBChat.getUnread());
    }

    @Test
    void testMultipleMessages_CorrectlyIncrementsUnreadCount() throws Exception {
        authAs(userA);
        testTemplate().reset();

        for (int i = 1; i <= 6; i++) {
            SendMessageDTO sendMessageDTO = new SendMessageDTO();
            sendMessageDTO.setChatId(chatAB.getChatId());
            sendMessageDTO.setContent("Message " + i);
            sendMessageDTO.setFile(false);

            mockMvc.perform(post("/api/messages/send")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(objectMapper.writeValueAsString(sendMessageDTO)))
                    .andExpect(status().isOk());
            entityManager.clear();

            List<String> destinations = testTemplate().getSentDestinations();
            List<Object> payloads = testTemplate().getSentPayloads();
            assertTrue(destinations.contains("/topic/" + userB.getUserId() + "/unread-count"));
            int index = destinations.lastIndexOf("/topic/" + userB.getUserId() + "/unread-count");
            UnreadCountUpdateDTO unreadCountUpdateDTO = (UnreadCountUpdateDTO) payloads.get(index);
            assertEquals(i, unreadCountUpdateDTO.getTotalUnreadCount());
            assertEquals(i, unreadCountUpdateDTO.getUserChatUnreadCount());
            assertEquals(userBChatAB.getUserChatId(), unreadCountUpdateDTO.getUserChatId());
        }

        UserChat updatedUserBChat = userChatRepository.findByChatIdAndUserId(chatAB.getChatId(), userB.getUserId()).orElseThrow();
        assertEquals(6, updatedUserBChat.getUnread());

        authAs(userB);
        mockMvc.perform(get("/api/messages/unread-count"))
                .andExpect(status().isOk())
                .andExpect(content().string("6"));
    }

    @Test
    void testReadMessage_DecreasesUnreadCount() throws Exception {
        authAs(userA);
        Message message = messageRepository.save(Message.builder()
                .chatId(chatAB.getChatId())
                .senderId(userA.getUserId())
                .content("Unread message")
                .status(MessageStatus.SENT)
                .isFile(false)
                .isEdited(false)
                .build());

        testTemplate().reset();

        userBChatAB.setUnread(1);
        userChatRepository.save(userBChatAB);

        authAs(userB);
        UpdateMessageStatusDTO statusUpdate = new UpdateMessageStatusDTO();
        statusUpdate.setMessageStatus(MessageStatus.DELIVERED);
        mockMvc.perform(patch("/api/messages/{messageId}/status", message.getMessageId())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(statusUpdate)))
                .andExpect(status().isOk());

        statusUpdate.setMessageStatus(MessageStatus.READ);
        mockMvc.perform(patch("/api/messages/{messageId}/status", message.getMessageId())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(statusUpdate)))
                .andExpect(status().isOk());
        entityManager.clear();

        UserChat updatedUserBChat = userChatRepository.findById(userBChatAB.getUserChatId()).orElseThrow();
        assertEquals(0, updatedUserBChat.getUnread());

        List<String> destinations = testTemplate().getSentDestinations();
        List<Object> payloads = testTemplate().getSentPayloads();
        assertTrue(destinations.contains("/topic/" + userB.getUserId() + "/unread-count"));
        int index = destinations.lastIndexOf("/topic/" + userB.getUserId() + "/unread-count");
        UnreadCountUpdateDTO unreadCountUpdateDTO = (UnreadCountUpdateDTO) payloads.get(index);
        assertEquals(0, unreadCountUpdateDTO.getTotalUnreadCount());
        assertEquals(0, unreadCountUpdateDTO.getUserChatUnreadCount());
        assertEquals(userBChatAB.getUserChatId(), unreadCountUpdateDTO.getUserChatId());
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

        userBChatAB.setUnread(1);
        userChatRepository.save(userBChatAB);

        testTemplate().reset();
        mockMvc.perform(delete("/api/messages/{messageId}", message.getMessageId()))
                .andExpect(status().isNoContent());
        entityManager.clear();

        UserChat updatedUserBChat = userChatRepository.findById(userBChatAB.getUserChatId()).orElseThrow();
        assertEquals(0, updatedUserBChat.getUnread());

        List<String> destinations = testTemplate().getSentDestinations();
        List<Object> payloads = testTemplate().getSentPayloads();
        assertTrue(destinations.contains("/topic/" + userB.getUserId() + "/unread-count"));
        int index = destinations.lastIndexOf("/topic/" + userB.getUserId() + "/unread-count");
        UnreadCountUpdateDTO unreadCountUpdateDTO = (UnreadCountUpdateDTO) payloads.get(index);
        assertEquals(0, unreadCountUpdateDTO.getTotalUnreadCount());
        assertEquals(0, unreadCountUpdateDTO.getUserChatUnreadCount());
        assertEquals(userBChatAB.getUserChatId(), unreadCountUpdateDTO.getUserChatId());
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

        assertEquals(0, userBChatAB.getUnread());

        testTemplate().reset();
        mockMvc.perform(delete("/api/messages/{messageId}", message.getMessageId()))
                .andExpect(status().isNoContent());
        entityManager.clear();

        UserChat updatedUserBChat = userChatRepository.findById(userBChatAB.getUserChatId()).orElseThrow();
        assertEquals(0, updatedUserBChat.getUnread());

        assertFalse(testTemplate().getSentDestinations().contains("/topic/" + userB.getUserId() + "/unread-count"));
    }

    @Test
    void testTotalUnreadCount_AcrossMultipleChats() throws Exception {
        authAs(userA);
        testTemplate().reset();

        for (int i = 0; i < 2; i++) {
            SendMessageDTO msg = new SendMessageDTO();
            msg.setChatId(chatAB.getChatId());
            msg.setContent("Message from A");
            msg.setFile(false);
            mockMvc.perform(post("/api/messages/send")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(objectMapper.writeValueAsString(msg)))
                    .andExpect(status().isOk());
        }
        entityManager.clear();

        List<String> destinations = testTemplate().getSentDestinations();
        List<Object> payloads = testTemplate().getSentPayloads();
        assertTrue(destinations.contains("/topic/" + userB.getUserId() + "/unread-count"));
        int index = destinations.lastIndexOf("/topic/" + userB.getUserId() + "/unread-count");
        UnreadCountUpdateDTO unreadCountUpdateDTO = (UnreadCountUpdateDTO) payloads.get(index);
        assertEquals(2L, unreadCountUpdateDTO.getTotalUnreadCount());
        assertEquals(2, unreadCountUpdateDTO.getUserChatUnreadCount());
        assertEquals(userBChatAB.getUserChatId(), unreadCountUpdateDTO.getUserChatId());

        authAs(userC);
        for (int i = 0; i < 3; i++) {
            SendMessageDTO msg = new SendMessageDTO();
            msg.setChatId(chatBC.getChatId());
            msg.setContent("Message from C");
            msg.setFile(false);
            mockMvc.perform(post("/api/messages/send")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(objectMapper.writeValueAsString(msg)))
                    .andExpect(status().isOk());
        }
        entityManager.clear();

        destinations = testTemplate().getSentDestinations();
        payloads = testTemplate().getSentPayloads();
        index = destinations.lastIndexOf("/topic/" + userB.getUserId() + "/unread-count");
        unreadCountUpdateDTO = (UnreadCountUpdateDTO) payloads.get(index);
        assertEquals(5L, unreadCountUpdateDTO.getTotalUnreadCount());
        assertEquals(3, unreadCountUpdateDTO.getUserChatUnreadCount());
        assertEquals(userBChatBC.getUserChatId(), unreadCountUpdateDTO.getUserChatId());

        authAs(userB);
        mockMvc.perform(get("/api/messages/unread-count"))
                .andExpect(status().isOk())
                .andExpect(content().string("5"));
    }

    @Test
    void testMessageStatusTransitions_OnlyREADDecreasesCount() throws Exception {
        authAs(userA);
        Message message = messageRepository.save(Message.builder()
                .chatId(chatAB.getChatId())
                .senderId(userA.getUserId())
                .content("Test status transitions")
                .status(MessageStatus.SENT)
                .isFile(false)
                .isEdited(false)
                .build());

        userBChatAB.setUnread(1);
        userChatRepository.save(userBChatAB);

        authAs(userB);
        UpdateMessageStatusDTO statusUpdate = new UpdateMessageStatusDTO();
        statusUpdate.setMessageStatus(MessageStatus.DELIVERED);
        mockMvc.perform(patch("/api/messages/{messageId}/status", message.getMessageId())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(statusUpdate)))
                .andExpect(status().isOk());

        UserChat chat1 = userChatRepository.findById(userBChatAB.getUserChatId()).orElseThrow();
        assertEquals(1, chat1.getUnread());

        statusUpdate.setMessageStatus(MessageStatus.READ);
        testTemplate().reset();
        mockMvc.perform(patch("/api/messages/{messageId}/status", message.getMessageId())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(statusUpdate)))
                .andExpect(status().isOk());
        entityManager.clear();

        List<String> destinations = testTemplate().getSentDestinations();
        List<Object> payloads = testTemplate().getSentPayloads();
        assertTrue(destinations.contains("/topic/" + userB.getUserId() + "/unread-count"));
        int index = destinations.lastIndexOf("/topic/" + userB.getUserId() + "/unread-count");
        UnreadCountUpdateDTO unreadCountUpdateDTO = (UnreadCountUpdateDTO) payloads.get(index);
        assertEquals(0, unreadCountUpdateDTO.getTotalUnreadCount());
        assertEquals(0, unreadCountUpdateDTO.getUserChatUnreadCount());
        assertEquals(userBChatAB.getUserChatId(), unreadCountUpdateDTO.getUserChatId());

        UserChat chat2 = userChatRepository.findById(userBChatAB.getUserChatId()).orElseThrow();
        assertEquals(0, chat2.getUnread());
    }

    @Test
    void sendMessage_Success() throws Exception {
        authAs(userA);
        SendMessageDTO sendMessageDTO = new SendMessageDTO();
        sendMessageDTO.setChatId(chatAB.getChatId());
        sendMessageDTO.setContent("Test message");
        sendMessageDTO.setFile(false);

        mockMvc.perform(post("/api/messages/send")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(sendMessageDTO)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content").value("Test message"))
                .andExpect(jsonPath("$.senderId").value(userA.getUserId().toString()))
                .andExpect(jsonPath("$.chatId").value(chatAB.getChatId().toString()))
                .andExpect(jsonPath("$.status").value("SENT"));

        entityManager.clear();
        assertEquals(4, messageRepository.count());
    }

    @Test
    void sendMessage_WithReply_Success() throws Exception {
        authAs(userA);
        SendMessageDTO sendMessageDTO = new SendMessageDTO();
        sendMessageDTO.setChatId(chatAB.getChatId());
        sendMessageDTO.setContent("Reply to message");
        sendMessageDTO.setFile(false);
        sendMessageDTO.setReplyToMessageId(messageFromB.getMessageId());

        mockMvc.perform(post("/api/messages/send")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(sendMessageDTO)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content").value("Reply to message"))
                .andExpect(jsonPath("$.replyToMessageId").value(messageFromB.getMessageId().toString()));

        entityManager.clear();
        assertEquals(4, messageRepository.count());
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
    void sendMessage_NonExistentReplyMessage_ShouldFail() throws Exception {
        authAs(userA);
        SendMessageDTO sendMessageDTO = new SendMessageDTO();
        sendMessageDTO.setChatId(chatAB.getChatId());
        sendMessageDTO.setContent("Reply to non-existent message");
        sendMessageDTO.setReplyToMessageId(UUID.randomUUID());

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
                .andExpect(jsonPath("$.content", hasSize(3)))
                .andExpect(jsonPath("$.totalElements").value(3));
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
                .andExpect(jsonPath("$.totalElements").value(8))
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
                .andExpect(jsonPath("$.content", hasSize(2)));
    }

    @Test
    void getMessageById_Success() throws Exception {
        authAs(userA);
        mockMvc.perform(get("/api/messages/{messageId}", messageFromA.getMessageId()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.messageId").value(messageFromA.getMessageId().toString()))
                .andExpect(jsonPath("$.content").value("Hello from A"));
    }

    @Test
    void getMessageById_NonExistentMessage_ShouldFail() throws Exception {
        authAs(userA);
        mockMvc.perform(get("/api/messages/{messageId}", UUID.randomUUID()))
                .andExpect(status().isNotFound());
    }

    @Test
    void updateMessageContent_Success() throws Exception {
        authAs(userA);
        UpdateMessageContentDTO updateDTO = new UpdateMessageContentDTO();
        updateDTO.setContent("Updated content");

        mockMvc.perform(patch("/api/messages/{messageId}/content", messageFromA.getMessageId())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(updateDTO)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content").value("Updated content"))
                .andExpect(jsonPath("$.edited").value(true));

        Message updatedMessage = messageRepository.findById(messageFromA.getMessageId()).orElseThrow();
        assertEquals("Updated content", updatedMessage.getContent());
        assertTrue(updatedMessage.isEdited());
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
    void updateMessageStatus_BySender_ShouldFail() throws Exception {
        authAs(userA);
        UpdateMessageStatusDTO updateDTO = new UpdateMessageStatusDTO();
        updateDTO.setMessageStatus(MessageStatus.DELIVERED);

        mockMvc.perform(patch("/api/messages/{messageId}/status", messageFromA.getMessageId())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(updateDTO)))
                .andExpect(status().isForbidden());
    }

    @Test
    void updateMessageStatus_SentToRead_ShouldFail() throws Exception {
        authAs(userB);
        UpdateMessageStatusDTO updateDTO = new UpdateMessageStatusDTO();
        updateDTO.setMessageStatus(MessageStatus.READ);

        mockMvc.perform(patch("/api/messages/{messageId}/status", messageFromA.getMessageId())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(updateDTO)))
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
                .andExpect(jsonPath("$.userId").value(userA.getUserId().toString()))
                .andExpect(jsonPath("$.reactionType").value("LIKE"));

        assertEquals(1, messageReactionRepository.count());
        Optional<MessageReaction> savedReaction = messageReactionRepository.findByMessageId(messageFromB.getMessageId());
        assertTrue(savedReaction.isPresent());
        assertEquals(MessageReact.LIKE, savedReaction.get().getReactionType());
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
                .andExpect(jsonPath("$.reactionType").value("LOVE"));

        assertEquals(1, messageReactionRepository.count());
        Optional<MessageReaction> updatedReaction = messageReactionRepository.findByMessageId(messageFromB.getMessageId());
        assertTrue(updatedReaction.isPresent());
        assertEquals(MessageReact.LOVE, updatedReaction.get().getReactionType());
    }

    @Test
    void sendMessage_WithEmptyContent_ShouldSuccess() throws Exception {
        authAs(userA);
        SendMessageDTO sendMessageDTO = new SendMessageDTO();
        sendMessageDTO.setChatId(chatAB.getChatId());
        sendMessageDTO.setContent("");
        sendMessageDTO.setFile(false);

        mockMvc.perform(post("/api/messages/send")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(sendMessageDTO)))
                .andExpect(status().isOk());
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
                .andExpect(jsonPath("$.file").value(true));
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
    void removeMessageReaction_Success() throws Exception {
        authAs(userA);
        UpdateMessageReactDTO updateDTO = new UpdateMessageReactDTO();
        updateDTO.setMessageReact(MessageReact.LIKE);

        mockMvc.perform(put("/api/messages/{messageId}/reaction", messageFromB.getMessageId())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(updateDTO)))
                .andExpect(status().isOk());

        mockMvc.perform(delete("/api/messages/{messageId}/reaction", messageFromB.getMessageId()))
                .andExpect(status().isNoContent());

        Optional<MessageReaction> reaction = messageReactionRepository.findByMessageId(messageFromB.getMessageId());
        assertFalse(reaction.isPresent());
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
    void sendMessage_AfterReceiverDeletedUserChat_RecreatesChat() throws Exception {
        userChatRepository.deleteById(userBChatAB.getUserChatId());
        entityManager.clear();

        assertFalse(userChatRepository.findByChatIdAndUserId(chatAB.getChatId(), userB.getUserId()).isPresent());

        authAs(userA);
        SendMessageDTO sendMessageDTO = new SendMessageDTO();
        sendMessageDTO.setChatId(chatAB.getChatId());
        sendMessageDTO.setContent("Chat reappears");
        sendMessageDTO.setFile(false);

        mockMvc.perform(post("/api/messages/send")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(sendMessageDTO)))
                .andExpect(status().isOk());
        entityManager.clear();

        UserChat recreated = userChatRepository.findByChatIdAndUserId(chatAB.getChatId(), userB.getUserId()).orElseThrow();
        assertEquals(1, recreated.getUnread());
    }

    @Test
    void sendMessage_ReplyFromOtherChat_ShouldFail() throws Exception {
        Message messageInOtherChat = messageRepository.save(Message.builder()
                .chatId(chatBC.getChatId())
                .senderId(userC.getUserId())
                .content("Other chat message")
                .status(MessageStatus.SENT)
                .isFile(false)
                .isEdited(false)
                .build());

        authAs(userA);
        SendMessageDTO sendMessageDTO = new SendMessageDTO();
        sendMessageDTO.setChatId(chatAB.getChatId());
        sendMessageDTO.setContent("Invalid reply");
        sendMessageDTO.setReplyToMessageId(messageInOtherChat.getMessageId());

        mockMvc.perform(post("/api/messages/send")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(sendMessageDTO)))
                .andExpect(status().isBadRequest());
    }

    @Test
    void getMessagesByChat_DeterministicOrderWithEqualTimestamps() throws Exception {
        authAs(userA);
        Chat isolatedChat = chatRepository.save(Chat.builder()
                .user1Id(userA.getUserId())
                .user2Id(userC.getUserId())
                .build());
        userChatRepository.save(TestDataUtil.userChat(isolatedChat.getChatId(), userA.getUserId()));
        userChatRepository.save(TestDataUtil.userChat(isolatedChat.getChatId(), userC.getUserId()));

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
    void deleteMessage_AnotherUserMessage_ShouldFail() throws Exception {
        authAs(userA);
        mockMvc.perform(delete("/api/messages/{messageId}", messageFromB.getMessageId()))
                .andExpect(status().isForbidden());
    }
}
