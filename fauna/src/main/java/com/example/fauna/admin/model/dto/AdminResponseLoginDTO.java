package com.example.fauna.admin.model.dto;

import com.example.fauna._common.model.dto.TokenDTO;
import lombok.AllArgsConstructor;
import lombok.Data;

import java.util.UUID;
@Data
@AllArgsConstructor
public class AdminResponseLoginDTO {
    private String message;
    private TokenDTO tokenDTO;
    private UUID adminId;
}
