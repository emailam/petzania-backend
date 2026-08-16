package com.example.fauna.user.service.impl;

import com.example.fauna.user.model.dto.email.EmailRequestDTO;
import com.example.fauna.user.model.exception.EmailNotSent;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.sendgrid.Method;
import com.sendgrid.Request;
import com.sendgrid.Response;
import com.sendgrid.SendGrid;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.io.IOException;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class EmailServiceTest {

    @Mock
    private SendGrid sendGrid;

    private EmailService emailService;

    @BeforeEach
    void setUp() {
        emailService = new EmailService(sendGrid);
    }

    @Test
    void sendEmail_validRequest_sendsExpectedPayload() throws Exception {
        when(sendGrid.api(any(Request.class)))
                .thenReturn(new Response(202, "", Map.of()));

        emailService.sendEmail(emailRequest());

        ArgumentCaptor<Request> requestCaptor = ArgumentCaptor.forClass(Request.class);
        verify(sendGrid).api(requestCaptor.capture());

        Request request = requestCaptor.getValue();
        assertEquals(Method.POST, request.getMethod());
        assertEquals("mail/send", request.getEndpoint());

        JsonNode payload = new ObjectMapper().readTree(request.getBody());
        assertEquals("no-reply@example.com", payload.path("from").path("email").asText());
        assertEquals("user@example.com",
                payload.path("personalizations").get(0).path("to").get(0).path("email").asText());
        assertEquals("Verification code", payload.path("subject").asText());
        assertEquals("text/plain", payload.path("content").get(0).path("type").asText());
        assertEquals("Your code is 123456", payload.path("content").get(0).path("value").asText());
    }

    @Test
    void sendEmail_sendGridRejectsRequest_throwsEmailNotSent() throws IOException {
        when(sendGrid.api(any(Request.class)))
                .thenReturn(new Response(400, "rejected", Map.of()));

        EmailNotSent exception = assertThrows(
                EmailNotSent.class,
                () -> emailService.sendEmail(emailRequest()));

        assertEquals("Email could not be sent.", exception.getMessage());
    }

    @Test
    void sendEmail_connectionFails_throwsEmailNotSent() throws IOException {
        when(sendGrid.api(any(Request.class)))
                .thenThrow(new IOException("connection failed"));

        EmailNotSent exception = assertThrows(
                EmailNotSent.class,
                () -> emailService.sendEmail(emailRequest()));

        assertEquals("Email could not be sent.", exception.getMessage());
    }

    private EmailRequestDTO emailRequest() {
        EmailRequestDTO request = new EmailRequestDTO();
        request.setFrom("no-reply@example.com");
        request.setTo("user@example.com");
        request.setSubject("Verification code");
        request.setBody("Your code is 123456");
        return request;
    }
}
