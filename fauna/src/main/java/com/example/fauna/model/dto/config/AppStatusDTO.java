package com.example.fauna.model.dto.config;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@NoArgsConstructor
@AllArgsConstructor
public class AppStatusDTO {
    private MaintenanceStatusDTO maintenance;
}
