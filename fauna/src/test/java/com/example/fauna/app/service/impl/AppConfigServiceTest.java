package com.example.fauna.app.service.impl;

import com.example.fauna.app.model.dto.AppConfigEntryDTO;
import com.example.fauna.app.model.dto.AppStatusDTO;
import com.example.fauna.app.model.dto.MaintenanceConfigValue;
import com.example.fauna.app.model.entity.AppConfig;
import com.example.fauna.app.model.exception.AppConfigNotFound;
import com.example.fauna.app.repository.AppConfigRepository;
import com.example.fauna.app.service.contract.IAppConversionService;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.MockitoAnnotations;

import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

import static com.example.fauna.app.constant.AppConstants.MAINTENANCE_CONFIG_KEY;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class AppConfigServiceTest {

    @Mock
    private AppConfigRepository appConfigRepository;

    @Mock
    private IAppConversionService appConversionService;

    private final ObjectMapper objectMapper = new ObjectMapper();
    private AppConfigService appConfigService;

    @BeforeEach
    void setUp() {
        MockitoAnnotations.openMocks(this);
        appConfigService = new AppConfigService(appConfigRepository, objectMapper, appConversionService);
        // Conversion is a straight field copy; mirror it so DTO assertions reflect the entity.
        when(appConversionService.mapToAppConfigEntryDTO(any())).thenAnswer(invocation -> {
            AppConfig config = invocation.getArgument(0);
            return config == null ? null : new AppConfigEntryDTO(
                    config.getConfigKey(),
                    config.getConfigValue(),
                    config.getUpdatedAt(),
                    config.getUpdatedBy());
        });
    }

    private AppConfig maintenanceConfig(boolean enabled, String message, UUID updatedBy) {
        JsonNode value = objectMapper.valueToTree(new MaintenanceConfigValue(enabled, message));
        return new AppConfig(MAINTENANCE_CONFIG_KEY, value, Instant.now(), updatedBy);
    }

    private void stubMaintenance(boolean enabled, String message) {
        when(appConfigRepository.findByConfigKey(MAINTENANCE_CONFIG_KEY))
                .thenReturn(Optional.of(maintenanceConfig(enabled, message, null)));
    }

    @Test
    void isMaintenanceEnabled_readsConfigFlag() {
        stubMaintenance(false, "all good");
        assertFalse(appConfigService.isMaintenanceEnabled());

        stubMaintenance(true, "down");
        assertTrue(appConfigService.isMaintenanceEnabled());
    }

    @Test
    void getMaintenanceMessage_readsConfigMessage() {
        stubMaintenance(false, "under maintenance soon");
        assertEquals("under maintenance soon", appConfigService.getMaintenanceMessage());
    }

    @Test
    void getAppStatus_reflectsConfigState() {
        stubMaintenance(true, "Server upgrade");

        AppStatusDTO status = appConfigService.getAppStatus();

        assertNotNull(status.getMaintenance());
        assertTrue(status.getMaintenance().isEnabled());
        assertEquals("Server upgrade", status.getMaintenance().getMessage());
    }

    @Test
    void getConfig_returnsMaintenanceEntry() {
        stubMaintenance(false, "hello");

        AppConfigEntryDTO entry = appConfigService.getConfig(MAINTENANCE_CONFIG_KEY);

        assertEquals(MAINTENANCE_CONFIG_KEY, entry.getKey());
        assertNotNull(entry.getValue());
        assertFalse(entry.getValue().get("enabled").asBoolean());
        assertNotNull(entry.getUpdatedAt());
    }

    @Test
    void getConfig_unknownKey_throwsNotFound() {
        when(appConfigRepository.findByConfigKey("does-not-exist")).thenReturn(Optional.empty());

        assertThrows(AppConfigNotFound.class, () -> appConfigService.getConfig("does-not-exist"));
    }

    @Test
    void updateConfig_persistsNewValueAndRecordsUpdatedBy() {
        stubMaintenance(false, "before");
        when(appConfigRepository.save(any(AppConfig.class))).thenAnswer(invocation -> invocation.getArgument(0));
        UUID adminId = UUID.randomUUID();

        JsonNode newValue = objectMapper.valueToTree(new MaintenanceConfigValue(true, "By admin"));
        AppConfigEntryDTO updated = appConfigService.updateConfig(MAINTENANCE_CONFIG_KEY, newValue, adminId);

        ArgumentCaptor<AppConfig> captor = ArgumentCaptor.forClass(AppConfig.class);
        verify(appConfigRepository).save(captor.capture());
        AppConfig saved = captor.getValue();
        assertEquals(adminId, saved.getUpdatedBy());
        assertTrue(saved.getConfigValue().get("enabled").asBoolean());
        assertEquals("By admin", saved.getConfigValue().get("message").asText());

        assertEquals(adminId, updated.getUpdatedBy());
        assertTrue(updated.getValue().get("enabled").asBoolean());
        assertNotNull(updated.getUpdatedAt());
    }
}
