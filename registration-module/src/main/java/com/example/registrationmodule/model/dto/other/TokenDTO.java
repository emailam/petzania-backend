package com.example.registrationmodule.model.dto.other;

import lombok.AllArgsConstructor;
import lombok.Data;

@Data
@AllArgsConstructor
public class TokenDTO {
    String accessToken;
    String refreshToken;
}
