package com.example.fauna.service;

import com.example.fauna.exception.config.AppConfigNotFound;
import com.example.fauna.model.dto.config.AppConfigEntryDTO;
import com.example.fauna.model.dto.config.AppStatusDTO;
import com.example.fauna.model.dto.config.MaintenanceConfigValue;
import com.example.fauna.service._impl.config.AppConfigService;
import com.example.fauna.support.IntegrationTestBase;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.cache.CacheManager;

import java.util.UUID;

import static com.example.fauna.constant.Constants.APP_CONFIG_CACHE_NAME;
import static com.example.fauna.constant.Constants.MAINTENANCE_CONFIG_KEY;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

public class AppConfigServiceTest extends IntegrationTestBase {

    @Autowired
    private AppConfigService appConfigService;

    @Autowired
    private CacheManager cacheManager;

    @Test
    void defaultMaintenanceDisabled() {
        assertFalse(appConfigService.isMaintenanceEnabled());
    }

    @Test
    void defaultMaintenanceMessage_matchesSeed() {
        assertTrue(appConfigService.getMaintenanceMessage().contains("maintenance"));
    }

    @Test
    void getAppStatus_reflectsDefaultState() {
        AppStatusDTO status = appConfigService.getAppStatus();

        assertNotNull(status.getMaintenance());
        assertFalse(status.getMaintenance().isEnabled());
        assertNotNull(status.getMaintenance().getMessage());
    }

    @Test
    void getAppStatus_reflectsUpdatedConfig() {
        appConfigService.updateConfig(
                MAINTENANCE_CONFIG_KEY,
                objectMapper.valueToTree(new MaintenanceConfigValue(true, "Server upgrade")),
                UUID.randomUUID()
        );

        AppStatusDTO status = appConfigService.getAppStatus();

        assertTrue(status.getMaintenance().isEnabled());
        assertEquals("Server upgrade", status.getMaintenance().getMessage());
    }

    @Test
    void getConfig_returnsMaintenanceEntry() {
        AppConfigEntryDTO entry = appConfigService.getConfig(MAINTENANCE_CONFIG_KEY);

        assertEquals(MAINTENANCE_CONFIG_KEY, entry.getKey());
        assertNotNull(entry.getValue());
        assertFalse(entry.getValue().get("enabled").asBoolean());
        assertNotNull(entry.getUpdatedAt());
    }

    @Test
    void getConfig_unknownKey_throwsNotFound() {
        assertThrows(AppConfigNotFound.class, () -> appConfigService.getConfig("does-not-exist"));
    }

    @Test
    void updateConfig_evictsCacheAndUpdatesMessage() {
        appConfigService.updateConfig(
                MAINTENANCE_CONFIG_KEY,
                objectMapper.valueToTree(new MaintenanceConfigValue(true, "Test maintenance")),
                UUID.randomUUID()
        );
        assertTrue(appConfigService.isMaintenanceEnabled());
        assertEquals("Test maintenance", appConfigService.getMaintenanceMessage());

        var cache = cacheManager.getCache(APP_CONFIG_CACHE_NAME);
        assertNotNull(cache);
        assertNotNull(cache.get("maintenanceEnabled"));

        appConfigService.updateConfig(
                MAINTENANCE_CONFIG_KEY,
                objectMapper.valueToTree(new MaintenanceConfigValue(false, "All clear")),
                UUID.randomUUID()
        );
        assertFalse(appConfigService.isMaintenanceEnabled());
        assertEquals("All clear", appConfigService.getMaintenanceMessage());
    }

    @Test
    void updateConfig_recordsUpdatedBy() {
        UUID adminId = UUID.randomUUID();

        AppConfigEntryDTO updated = appConfigService.updateConfig(
                MAINTENANCE_CONFIG_KEY,
                objectMapper.valueToTree(new MaintenanceConfigValue(true, "By admin")),
                adminId
        );

        assertEquals(adminId, updated.getUpdatedBy());
        assertNotNull(updated.getUpdatedAt());
    }
}
