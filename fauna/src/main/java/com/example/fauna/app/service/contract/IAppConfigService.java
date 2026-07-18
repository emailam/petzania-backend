package com.example.fauna.app.service.contract;

import com.example.fauna.app.model.dto.AppConfigEntryDTO;
import com.example.fauna.app.model.dto.AppStatusDTO;
import com.fasterxml.jackson.databind.JsonNode;

import java.util.UUID;

public interface IAppConfigService {

    boolean isMaintenanceEnabled();

    String getMaintenanceMessage();

    AppStatusDTO getAppStatus();

    AppConfigEntryDTO getConfig(String key);

    AppConfigEntryDTO updateConfig(String key, JsonNode value, UUID adminId);
}
