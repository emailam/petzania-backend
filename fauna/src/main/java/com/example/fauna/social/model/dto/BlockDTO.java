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
public class BlockDTO {
    private UUID blockId;
    private ConciseUserDTO blocker;
    private ConciseUserDTO blocked;
    private Instant createdAt;
}
