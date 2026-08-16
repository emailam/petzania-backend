package com.example.fauna.user.service.impl;

import com.example.fauna.user.model.dto.email.EmailRequestDTO;
import com.example.fauna.user.model.exception.EmailNotSent;
import com.example.fauna.user.service.contract.IEmailService;
import com.sendgrid.Method;
import com.sendgrid.Request;
import com.sendgrid.Response;
import com.sendgrid.SendGrid;
import com.sendgrid.helpers.mail.Mail;
import com.sendgrid.helpers.mail.objects.Content;
import com.sendgrid.helpers.mail.objects.Email;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Service;

import java.io.IOException;

@Service
@Profile("!dev & !test")
@Slf4j
public class EmailService implements IEmailService {
    private final SendGrid sendGrid;

    public EmailService(SendGrid sendGrid) {
        this.sendGrid = sendGrid;
    }

    @Override
    public void sendEmail(EmailRequestDTO request) {
        Mail mail = new Mail(
                new Email(request.getFrom()),
                request.getSubject(),
                new Email(request.getTo()),
                new Content("text/plain", request.getBody()));

        Request sendGridRequest = new Request();
        try {
            sendGridRequest.setMethod(Method.POST);
            sendGridRequest.setEndpoint("mail/send");
            sendGridRequest.setBody(mail.build());

            Response response = sendGrid.api(sendGridRequest);
            if (response.getStatusCode() < 200 || response.getStatusCode() >= 300) {
                log.error("SendGrid rejected email with status {}: {}",
                        response.getStatusCode(), response.getBody());
                throw new EmailNotSent("Email could not be sent.");
            }
        } catch (IOException exception) {
            log.error("Could not connect to SendGrid", exception);
            throw new EmailNotSent("Email could not be sent.");
        }
    }
}
