package com.example.fauna.user.service.impl;

import com.example.fauna.user.model.dto.email.EmailRequestDTO;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;

class NoopEmailServiceTest {

    private NoopEmailService noopEmailService;

    @BeforeEach
    void setUp() {
        noopEmailService = new NoopEmailService();
    }

    @Test
    void sendEmail_DoesNotThrow() {
        EmailRequestDTO request = new EmailRequestDTO();
        request.setTo("to@example.com");
        request.setSubject("Test Subject");
        request.setBody("Test Body");

        assertDoesNotThrow(() -> noopEmailService.sendEmail(request));
    }
}
