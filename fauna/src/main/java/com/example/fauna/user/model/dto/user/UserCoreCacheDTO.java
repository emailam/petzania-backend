package com.example.fauna.user.model.dto.user;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.Instant;
import java.util.UUID;

@Data
@AllArgsConstructor
@NoArgsConstructor
public class UserCoreCacheDTO {
    private UUID userId;
    private String username;
    private String email;
    private String name;
    private String bio;
    private UUID profilePictureMediaId;
    private boolean blocked;
    private Instant createdAt;
    private Instant updatedAt;
}
