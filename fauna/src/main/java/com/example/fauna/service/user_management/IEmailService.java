package com.example.fauna.service.user_management;

import com.example.fauna.model.dto.email.EmailRequestDTO;

public interface IEmailService {
    void sendEmail(EmailRequestDTO emailRequestDTO);
}
