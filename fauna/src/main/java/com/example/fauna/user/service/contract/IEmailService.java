package com.example.fauna.user.service.contract;

import com.example.fauna.user.model.dto.email.EmailRequestDTO;

public interface IEmailService {
    void sendEmail(EmailRequestDTO emailRequestDTO);
}
