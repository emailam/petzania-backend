package com.example.fauna.user.dto;

import lombok.AllArgsConstructor;
import lombok.Data;

@Data
@AllArgsConstructor
public class SignUpResponseDTO {
    private String message;
    private UserProfileDTO userProfileDTO;
}
