package com.example.fauna._common.model.entity;

import jakarta.persistence.*;
import lombok.Data;

import java.util.Date;
import java.util.UUID;

@Data
@Entity
public class RevokedRefreshToken {
    @Id
    @GeneratedValue(strategy = GenerationType.AUTO)
    private UUID id;


    @Column(unique = true, nullable = false, columnDefinition = "TEXT")
    private String token;
    private Date expirationTime;

}
