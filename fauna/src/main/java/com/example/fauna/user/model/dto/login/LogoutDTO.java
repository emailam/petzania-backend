package com.example.fauna.user.model.dto.login;

import jakarta.validation.constraints.NotBlank;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@AllArgsConstructor
@NoArgsConstructor
public class LogoutDTO {
    @NotBlank(message = "Refresh token is required.")
    private String refreshToken;
}
