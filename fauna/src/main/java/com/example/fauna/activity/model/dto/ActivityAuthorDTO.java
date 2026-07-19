package com.example.fauna.activity.model.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.UUID;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ActivityAuthorDTO {
    private UUID userId;
    private String username;
    private String profilePictureURL;
}
