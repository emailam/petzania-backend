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
public class FollowDTO {
    private UUID followId;
    private UserDTO follower;
    private UserDTO followed;
    private Instant createdAt;
}
