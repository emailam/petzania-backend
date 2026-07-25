package com.example.fauna.social.model.dto;

import com.example.fauna.user.model.dto.user.ConciseUserDTO;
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
    private ConciseUserDTO follower;
    private ConciseUserDTO followed;
    private Instant createdAt;
}
