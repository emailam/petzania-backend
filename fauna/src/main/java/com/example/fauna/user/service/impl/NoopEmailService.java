package com.example.fauna.user.service.impl;

import com.example.fauna.user.model.dto.email.EmailRequestDTO;
import com.example.fauna.user.service.contract.IEmailService;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Service;

@Service
@Profile({"dev", "test"})
@Slf4j
public class NoopEmailService  implements IEmailService {
    @Override
    public void sendEmail(EmailRequestDTO request) {
        log.debug("noop email to={}", request.getTo());
    }
}
