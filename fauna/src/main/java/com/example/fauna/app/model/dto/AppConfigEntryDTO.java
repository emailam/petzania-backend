package com.example.fauna._app.model.dto;

import com.fasterxml.jackson.databind.JsonNode;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.Instant;
import java.util.UUID;

@Data
@NoArgsConstructor
@AllArgsConstructor
public class AppConfigEntryDTO {
    private String key;
    private JsonNode value;
    private Instant updatedAt;
    private UUID updatedBy;
}
