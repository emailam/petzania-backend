package com.example.fauna.app.service.contract;

import com.example.fauna.app.model.dto.AppConfigEntryDTO;
import com.fasterxml.jackson.databind.JsonNode;

import java.util.UUID;

public interface IAppConfigService {

    AppConfigEntryDTO getConfig(String key);

    AppConfigEntryDTO upsertConfig(String key, JsonNode value, UUID adminId);

    boolean isMaintenanceEnabled();

    String getMaintenanceMessage();
}
