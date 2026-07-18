package com.example.fauna.user.model.dto.signup;

import com.example.fauna.user.model.dto.user.UserProfileDTO;
import lombok.AllArgsConstructor;
import lombok.Data;

@Data
@AllArgsConstructor
public class SignUpResponseDTO {
    private String message;
    private UserProfileDTO userProfileDTO;
}
