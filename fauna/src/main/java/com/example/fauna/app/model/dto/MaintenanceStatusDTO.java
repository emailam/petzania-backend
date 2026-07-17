package com.example.fauna._app.model.dto;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@NoArgsConstructor
@AllArgsConstructor
public class MaintenanceStatusDTO {
    private boolean enabled;
    private String message;
}
