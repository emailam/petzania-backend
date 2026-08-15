package com.example.fauna.user.model.dto.user;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.UUID;

@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class ConciseUserDTO {
    private UUID userId;
    private String username;
    private String name;
    private String profilePictureURL;
}
