package com.example.fauna._common.model;

import lombok.AllArgsConstructor;
import lombok.Data;

@Data
@AllArgsConstructor
public class TokenDTO {
    String accessToken;
    String refreshToken;
}
