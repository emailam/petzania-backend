package com.example.fauna.service.config;

import com.example.fauna.model.dto.config.AppConfigEntryDTO;
import com.example.fauna.model.dto.config.AppStatusDTO;
import com.fasterxml.jackson.databind.JsonNode;

import java.util.UUID;

public interface IAppConfigService {

    boolean isMaintenanceEnabled();

    String getMaintenanceMessage();

    AppStatusDTO getAppStatus();

    AppConfigEntryDTO getConfig(String key);

    AppConfigEntryDTO updateConfig(String key, JsonNode value, UUID adminId);
}
