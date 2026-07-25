package com.example.fauna.app.service.impl;

import com.example.fauna.app.model.dto.AppConfigEntryDTO;
import com.example.fauna.app.model.entity.AppConfig;
import com.example.fauna.app.model.exception.AppConfigNotFound;
import com.example.fauna.app.repository.AppConfigRepository;
import com.example.fauna.app.service.contract.IAppConfigService;
import com.example.fauna.app.service.contract.IAppConversionService;
import com.fasterxml.jackson.databind.JsonNode;
import jakarta.transaction.Transactional;
import lombok.RequiredArgsConstructor;
import org.springframework.cache.annotation.CacheEvict;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.util.UUID;

import static com.example.fauna.app.constant.AppConstants.MAINTENANCE_CONFIG_KEY;

@Service
@Transactional
@RequiredArgsConstructor
public class AppConfigService implements IAppConfigService {

    private static final String CACHE_NAME = "appConfig";
    private final AppConfigRepository appConfigRepository;
    private final IAppConversionService appConversionService;

    @Override
    public AppConfigEntryDTO getConfig(String key) {
        return appConversionService.mapToAppConfigEntryDTO(findConfig(key));
    }

    @Override
    @CacheEvict(value = CACHE_NAME, allEntries = true)
    public AppConfigEntryDTO upsertConfig(String key, JsonNode value, UUID adminId) {
        AppConfig config = appConfigRepository.findByConfigKey(key)
                .orElseGet(() -> AppConfig.builder().configKey(key).build());
        config.setConfigValue(value);
        config.setUpdatedAt(Instant.now());
        config.setUpdatedBy(adminId);
        return appConversionService.mapToAppConfigEntryDTO(appConfigRepository.save(config));
    }

    @Override
    @Cacheable(value = CACHE_NAME, key = "'maintenanceEnabled'")
    public boolean isMaintenanceEnabled() {
        return findConfig(MAINTENANCE_CONFIG_KEY).getConfigValue().path("enabled").asBoolean(false);
    }

    @Override
    @Cacheable(value = CACHE_NAME, key = "'maintenanceMessage'")
    public String getMaintenanceMessage() {
        return findConfig(MAINTENANCE_CONFIG_KEY).getConfigValue().path("message").asText("");
    }

    private AppConfig findConfig(String key) {
        return appConfigRepository.findByConfigKey(key)
                .orElseThrow(() -> new AppConfigNotFound("Config key not found: " + key));
    }
}
