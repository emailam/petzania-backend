package com.example.fauna.user.model.dto.login;

import com.example.fauna._common.model.dto.TokenDTO;
import lombok.AllArgsConstructor;
import lombok.Data;

import java.util.UUID;

@Data
@AllArgsConstructor
public class UserResponseLoginDTO {
    private String message;
    private TokenDTO tokenDTO;
    private UUID userId;
}
