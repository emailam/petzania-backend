package com.example.registrationmodule.model.event;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.sql.Timestamp;
import java.util.UUID;

@AllArgsConstructor
@NoArgsConstructor
@Builder
@Data
public class BlockEvent {
    @org.hibernate.validator.constraints.UUID
    private UUID blockId;

    @org.hibernate.validator.constraints.UUID
    private UUID blockerId;

    @org.hibernate.validator.constraints.UUID
    private UUID blockedId;

    private Timestamp createdAt;
}
