package com.example.fauna.user.service;

import com.example.fauna.user.dto.EmailRequestDTO;

public interface IEmailService {
    void sendEmail(EmailRequestDTO emailRequestDTO);
}
