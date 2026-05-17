package com.example.registrationmodule.service.user_management;

import com.example.registrationmodule.model.dto.email.EmailRequestDTO;

public interface IEmailService {
    void sendEmail(EmailRequestDTO emailRequestDTO);
}
