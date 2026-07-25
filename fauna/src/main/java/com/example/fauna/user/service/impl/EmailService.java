package com.example.fauna.user.service.impl;

import com.example.fauna.user.model.dto.email.EmailRequestDTO;
import com.example.fauna.user.service.contract.IEmailService;
import com.sendgrid.SendGrid;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Service;

@Service
@Profile("!dev")
public class EmailService implements IEmailService {
    private final SendGrid sendGrid;
    public EmailService(SendGrid sendGrid){
        this.sendGrid = sendGrid;
    }

    @Override
    public void sendEmail(EmailRequestDTO request) {
        // SendGrid send path temporarily disabled
    }
}
