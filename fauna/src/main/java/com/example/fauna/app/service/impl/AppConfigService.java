package com.example.fauna._app.service.impl;

import com.example.fauna._app.model.dto.MaintenanceConfigValue;
import com.example.fauna._app.model.entity.AppConfig;
import com.example.fauna._app.model.dto.AppConfigEntryDTO;
import com.example.fauna._app.model.dto.AppStatusDTO;
import com.example.fauna._app.model.dto.MaintenanceStatusDTO;
import com.example.fauna._app.model.exception.AppConfigNotFound;
import com.example.fauna._app.repository.AppConfigRepository;
import com.example.fauna._app.service.contract.IAppConfigService;
import com.example.fauna._app.service.contract.IAppConversionService;
import com.example.fauna._user.IUserConversionService;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.transaction.Transactional;
import lombok.RequiredArgsConstructor;
import org.springframework.cache.annotation.CacheEvict;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.util.UUID;

import static com.example.fauna._common.Constants.MAINTENANCE_CONFIG_KEY;

@Service
@Transactional
@RequiredArgsConstructor
public class AppConfigService implements IAppConfigService {

    private static final String CACHE_NAME = "appConfig";

    private final AppConfigRepository appConfigRepository;
    private final ObjectMapper objectMapper;
    private final IAppConversionService appConversionService;

    @Override
    @Cacheable(value = CACHE_NAME, key = "'maintenanceEnabled'")
    public boolean isMaintenanceEnabled() {
        return getMaintenanceConfig().isEnabled();
    }

    @Override
    @Cacheable(value = CACHE_NAME, key = "'maintenanceMessage'")
    public String getMaintenanceMessage() {
        return getMaintenanceConfig().getMessage();
    }

    @Override
    public AppStatusDTO getAppStatus() {
        return new AppStatusDTO(new MaintenanceStatusDTO(isMaintenanceEnabled(), getMaintenanceMessage()));
    }

    @Override
    public AppConfigEntryDTO getConfig(String key) {
        return appConversionService.mapToAppConfigEntryDTO(findConfig(key));
    }

    @Override
    @CacheEvict(value = CACHE_NAME, allEntries = true)
    public AppConfigEntryDTO updateConfig(String key, JsonNode value, UUID adminId) {
        AppConfig config = findConfig(key);
        config.setConfigValue(value);
        config.setUpdatedAt(Instant.now());
        config.setUpdatedBy(adminId);
        AppConfig saved = appConfigRepository.save(config);
        return appConversionService.mapToAppConfigEntryDTO(saved);
    }

    private MaintenanceConfigValue getMaintenanceConfig() {
        JsonNode value = findConfig(MAINTENANCE_CONFIG_KEY).getConfigValue();
        return objectMapper.convertValue(value, MaintenanceConfigValue.class);
    }

    private AppConfig findConfig(String key) {
        return appConfigRepository.findByConfigKey(key)
                .orElseThrow(() -> new AppConfigNotFound("Config key not found: " + key));
    }
}
