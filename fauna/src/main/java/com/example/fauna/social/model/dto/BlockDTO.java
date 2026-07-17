package com.example.fauna.social.model;

import com.example.fauna.user.UserDTO;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.Instant;
import java.util.UUID;

@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class BlockDTO {
    private UUID blockId;
    private UserDTO blocker;
    private UserDTO blocked;
    private Instant createdAt;
}
