package com.example.fauna.chat.controller;

import com.example.fauna.chat.model.dto.SendMessageDTO;
import com.example.fauna.chat.model.dto.UpdateMessageContentDTO;
import com.example.fauna.chat.model.dto.UpdateMessageReactDTO;
import com.example.fauna.chat.model.entity.Chat;
import com.example.fauna.chat.model.entity.Message;
import com.example.fauna.chat.model.enums.MessageReact;
import com.example.fauna.chat.model.enums.MessageStatus;
import com.example.fauna.chat.repository.ChatRepository;
import com.example.fauna.chat.repository.MessageRepository;
import com.example.fauna.social.model.entity.Block;
import com.example.fauna.social.repository.BlockRepository;
import com.example.fauna.support.IntegrationTestBase;
import com.example.fauna.support.TestDataUtil;
import com.example.fauna.user.model.entity.User;
import com.example.fauna.user.service.contract.IUserService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class BlockedChatWriteIntegrationTests extends IntegrationTestBase {

    @Autowired private IUserService userService;
    @Autowired private ChatRepository chatRepository;
    @Autowired private MessageRepository messageRepository;
    @Autowired private BlockRepository blockRepository;

    private User userA;
    private User userB;
    private Chat chatAB;
    private Message messageFromA;

    @BeforeEach
    void setUp() {
        userA = userService.saveUser(TestDataUtil.createTestUser("blockChatA"));
        userB = userService.saveUser(TestDataUtil.createTestUser("blockChatB"));
        chatAB = chatRepository.save(Chat.builder()
                .user1Id(userA.getUserId())
                .user2Id(userB.getUserId())
                .build());
        messageFromA = messageRepository.save(Message.builder()
                .chatId(chatAB.getChatId())
                .senderId(userA.getUserId())
                .content("hello")
                .status(MessageStatus.SENT)
                .isFile(false)
                .isEdited(false)
                .build());
        blockRepository.save(Block.builder().blockerId(userA.getUserId()).blockedId(userB.getUserId()).build());
    }

    private void authAs(User user) {
        var principal = new com.example.fauna.user.model.misc.UserPrincipal(user);
        principal.setGrantedAuthority(new SimpleGrantedAuthority("ROLE_USER"));
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(principal, null, principal.getAuthorities()));
    }

    @Test
    void blocked_canStillReadHistory() throws Exception {
        authAs(userA);
        mockMvc.perform(get("/api/messages/chat/{chatId}", chatAB.getChatId()))
                .andExpect(status().isOk());
    }

    @Test
    void blocked_cannotSend() throws Exception {
        authAs(userA);
        mockMvc.perform(post("/api/messages/send")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(SendMessageDTO.builder()
                                .chatId(chatAB.getChatId())
                                .content("nope")
                                .isFile(false)
                                .build())))
                .andExpect(status().isForbidden());
    }

    @Test
    void blocked_cannotEditOwnMessage() throws Exception {
        authAs(userA);
        mockMvc.perform(patch("/api/messages/{messageId}/content", messageFromA.getMessageId())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(UpdateMessageContentDTO.builder()
                                .content("edited")
                                .build())))
                .andExpect(status().isForbidden());
    }

    @Test
    void blocked_cannotDeleteOwnMessage() throws Exception {
        authAs(userA);
        mockMvc.perform(delete("/api/messages/{messageId}", messageFromA.getMessageId()))
                .andExpect(status().isForbidden());
    }

    @Test
    void blocked_cannotReact() throws Exception {
        Message fromB = messageRepository.save(Message.builder()
                .chatId(chatAB.getChatId())
                .senderId(userB.getUserId())
                .content("from b")
                .status(MessageStatus.SENT)
                .isFile(false)
                .isEdited(false)
                .build());
        authAs(userA);
        mockMvc.perform(put("/api/messages/{messageId}/reaction", fromB.getMessageId())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(UpdateMessageReactDTO.builder()
                                .messageReact(MessageReact.LIKE)
                                .build())))
                .andExpect(status().isForbidden());
    }

    @Test
    void blocked_canStillMarkMessagesRead() throws Exception {
        Message fromB = messageRepository.save(Message.builder()
                .chatId(chatAB.getChatId())
                .senderId(userB.getUserId())
                .content("incoming while blocked")
                .status(MessageStatus.SENT)
                .isFile(false)
                .isEdited(false)
                .build());

        authAs(userA);
        mockMvc.perform(patch("/api/messages/chat/{chatId}/read/{upToMessageId}",
                        chatAB.getChatId(), fromB.getMessageId()))
                .andExpect(status().isNoContent());

        assertEquals(MessageStatus.READ,
                messageRepository.findById(fromB.getMessageId()).orElseThrow().getStatus());
    }
}
