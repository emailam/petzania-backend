package com.example.fauna.model.dto.other;

import com.example.fauna.model.dto.user.UserProfileDTO;
import lombok.AllArgsConstructor;
import lombok.Data;

@Data
@AllArgsConstructor
public class SignUpResponseDTO {
    private String message;
    private UserProfileDTO userProfileDTO;
}
