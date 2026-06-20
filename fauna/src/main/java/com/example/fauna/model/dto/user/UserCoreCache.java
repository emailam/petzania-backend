package com.example.fauna.model.dto.user;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.UUID;

@Data
@AllArgsConstructor
@NoArgsConstructor
public class UserCoreCache {
    private UUID userId;
    private String username;
    private String email;
    private String name;
    private Integer loginTimes;
    private String bio;
    private String profilePictureURL;
    private String phoneNumber;
    private boolean blocked;
}
