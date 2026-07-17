package com.example.fauna._app.service.contract;

import com.example.fauna._app.model.dto.AppConfigEntryDTO;
import com.example.fauna._app.model.dto.AppStatusDTO;
import com.fasterxml.jackson.databind.JsonNode;

import java.util.UUID;

public interface IAppConfigService {

    boolean isMaintenanceEnabled();

    String getMaintenanceMessage();

    AppStatusDTO getAppStatus();

    AppConfigEntryDTO getConfig(String key);

    AppConfigEntryDTO updateConfig(String key, JsonNode value, UUID adminId);
}
