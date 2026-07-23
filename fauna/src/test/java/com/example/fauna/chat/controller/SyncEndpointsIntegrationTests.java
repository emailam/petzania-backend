package com.example.fauna.chat.controller;

import com.example.fauna.chat.model.entity.Chat;
import com.example.fauna.chat.model.entity.Message;
import com.example.fauna.chat.model.entity.UserChat;
import com.example.fauna.chat.model.enums.MessageStatus;
import com.example.fauna.chat.repository.ChatRepository;
import com.example.fauna.chat.repository.MessageRepository;
import com.example.fauna.chat.repository.UserChatRepository;
import com.example.fauna.notification.model.entity.Notification;
import com.example.fauna.notification.model.enums.NotificationStatus;
import com.example.fauna.notification.model.enums.NotificationType;
import com.example.fauna.notification.repository.NotificationRepository;
import com.example.fauna.support.IntegrationTestBase;
import com.example.fauna.support.TestDataUtil;
import com.example.fauna.user.model.entity.User;
import com.example.fauna.user.model.misc.UserPrincipal;
import com.example.fauna.user.repository.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.http.HttpHeaders;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.web.servlet.MvcResult;

import java.time.Instant;
import java.time.temporal.ChronoUnit;

import static org.hamcrest.Matchers.greaterThanOrEqualTo;
import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.hasSize;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@AutoConfigureMockMvc(addFilters = false)
public class SyncEndpointsIntegrationTests extends IntegrationTestBase {

    @Autowired private UserRepository userRepository;
    @Autowired private ChatRepository chatRepository;
    @Autowired private UserChatRepository userChatRepository;
    @Autowired private MessageRepository messageRepository;
    @Autowired private NotificationRepository notificationRepository;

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
        // userA has an unread message waiting -> hasNew should be true for chat + list sync.
        userChatRepository.save(UserChat.builder()
                .chatId(chatAB.getChatId()).userId(userA.getUserId())
                .pinned(false).unread(1).muted(false).build());
        userChatRepository.save(TestDataUtil.userChat(chatAB.getChatId(), userB.getUserId()));

        messageRepository.save(Message.builder()
                .chatId(chatAB.getChatId())
                .senderId(userB.getUserId())
                .content("Hi A")
                .status(MessageStatus.SENT)
                .isFile(false)
                .isEdited(false)
                .sentAt(Instant.now().minus(5, ChronoUnit.MINUTES))
                .build());
    }

    @Test
    void notificationSync_returnsDeltasAndHasNew_then304OnUnchangedEtag() throws Exception {
        notificationRepository.save(TestDataUtil.createTestNotification(
                userA.getUserId(), NotificationType.NEW_FOLLOWER, "followed you",
                NotificationStatus.UNREAD, Instant.now().minus(2, ChronoUnit.MINUTES)));

        authAs(userA);
        MvcResult result = mockMvc.perform(get("/api/notifications/sync"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.hasNew").value(true))
                .andExpect(jsonPath("$.items", hasSize(greaterThanOrEqualTo(1))))
                .andExpect(jsonPath("$.nextSince").exists())
                .andExpect(header().exists("ETag"))
                .andReturn();

        String etag = result.getResponse().getHeader(HttpHeaders.ETAG);
        assertNotNull(etag);

        // Same fingerprint -> 304, empty body.
        mockMvc.perform(get("/api/notifications/sync").header(HttpHeaders.IF_NONE_MATCH, etag))
                .andExpect(status().isNotModified());
    }

    @Test
    void notificationSync_sinceCursorExcludesOlderItems() throws Exception {
        notificationRepository.save(TestDataUtil.createTestNotification(
                userA.getUserId(), NotificationType.NEW_FOLLOWER, "old",
                NotificationStatus.UNREAD, Instant.now().minus(10, ChronoUnit.MINUTES)));

        authAs(userA);
        // since in the future -> no items, but hasNew still reflects unread existence.
        mockMvc.perform(get("/api/notifications/sync")
                        .param("since", Instant.now().plus(1, ChronoUnit.MINUTES).toString()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.hasNew").value(true))
                .andExpect(jsonPath("$.items", hasSize(0)));
    }

    @Test
    void chatSync_returnsChangedChatsWithHasNew() throws Exception {
        authAs(userA);
        MvcResult result = mockMvc.perform(get("/api/chats/sync"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.hasNew").value(true))
                .andExpect(jsonPath("$.chats", hasSize(greaterThanOrEqualTo(1))))
                .andExpect(jsonPath("$.chats[0].chatId").value(chatAB.getChatId().toString()))
                .andExpect(jsonPath("$.chats[0].hasNew").value(true))
                .andExpect(jsonPath("$.chats[0].lastMessage.content").value("Hi A"))
                .andExpect(header().exists("ETag"))
                .andReturn();

        String etag = result.getResponse().getHeader(HttpHeaders.ETAG);
        mockMvc.perform(get("/api/chats/sync").header(HttpHeaders.IF_NONE_MATCH, etag))
                .andExpect(status().isNotModified());
    }

    @Test
    void chatSync_sinceCursorExcludesUnchangedChats() throws Exception {
        authAs(userA);
        mockMvc.perform(get("/api/chats/sync")
                        .param("since", Instant.now().plus(1, ChronoUnit.MINUTES).toString()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.chats", hasSize(0)));
    }

    @Test
    void messageSync_participantReceivesMessages() throws Exception {
        authAs(userA);
        mockMvc.perform(get("/api/messages/sync").param("chatId", chatAB.getChatId().toString()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items", hasSize(greaterThanOrEqualTo(1))))
                .andExpect(jsonPath("$.nextSince").exists())
                .andExpect(header().exists("ETag"));
    }

    @Test
    void messageSync_nonParticipantForbidden() throws Exception {
        authAs(userC);
        mockMvc.perform(get("/api/messages/sync").param("chatId", chatAB.getChatId().toString()))
                .andExpect(status().isForbidden());
    }

    // Core polling contract: a soft-deleted message must still be delivered so the client can remove it.
    @Test
    void messageSync_deletedMessageSurfacesWithDeletedFlag() throws Exception {
        Message m = messageRepository.save(Message.builder()
                .chatId(chatAB.getChatId())
                .senderId(userB.getUserId())
                .content("to be deleted")
                .status(MessageStatus.SENT)
                .isFile(false)
                .isEdited(false)
                .sentAt(Instant.now())
                .build());
        messageRepository.deleteById(m.getMessageId()); // @SQLDelete -> sets deleted_at

        authAs(userA);
        mockMvc.perform(get("/api/messages/sync").param("chatId", chatAB.getChatId().toString()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items[?(@.deleted == true)]", hasSize(greaterThanOrEqualTo(1))))
                .andExpect(jsonPath("$.items[?(@.messageId == '" + m.getMessageId() + "')].deleted",
                        hasItem(true)));
    }

    @Test
    void messageSync_notModifiedThenChangesAfterNewMessage() throws Exception {
        authAs(userA);
        MvcResult first = mockMvc.perform(get("/api/messages/sync")
                        .param("chatId", chatAB.getChatId().toString()))
                .andExpect(status().isOk())
                .andExpect(header().exists("ETag"))
                .andReturn();
        String etag = first.getResponse().getHeader(HttpHeaders.ETAG);

        mockMvc.perform(get("/api/messages/sync")
                        .param("chatId", chatAB.getChatId().toString())
                        .header(HttpHeaders.IF_NONE_MATCH, etag))
                .andExpect(status().isNotModified());

        // A new message bumps the max updated_at fingerprint, so the stale ETag must no longer match.
        messageRepository.save(Message.builder()
                .chatId(chatAB.getChatId())
                .senderId(userB.getUserId())
                .content("newer")
                .status(MessageStatus.SENT)
                .isFile(false)
                .isEdited(false)
                .sentAt(Instant.now())
                .build());

        mockMvc.perform(get("/api/messages/sync")
                        .param("chatId", chatAB.getChatId().toString())
                        .header(HttpHeaders.IF_NONE_MATCH, etag))
                .andExpect(status().isOk());
    }
}
