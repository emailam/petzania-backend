package com.example.fauna.app.service.impl;

import com.example.fauna.app.model.dto.AppConfigEntryDTO;
import com.example.fauna.app.model.entity.AppConfig;
import com.example.fauna.app.model.exception.AppConfigNotFound;
import com.example.fauna.app.repository.AppConfigRepository;
import com.example.fauna.app.service.contract.IAppConversionService;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.MockitoAnnotations;

import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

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
        appConfigService = new AppConfigService(appConfigRepository, appConversionService);
        when(appConversionService.mapToAppConfigEntryDTO(any())).thenAnswer(invocation -> {
            AppConfig config = invocation.getArgument(0);
            return config == null ? null : new AppConfigEntryDTO(
                    config.getConfigKey(),
                    config.getConfigValue(),
                    config.getUpdatedAt(),
                    config.getUpdatedBy());
        });
    }

    @Test
    void isMaintenanceEnabled_readsEnabledFromJson() {
        ObjectNode value = objectMapper.createObjectNode();
        value.put("enabled", false);
        value.put("message", "ok");
        when(appConfigRepository.findByConfigKey("maintenance"))
                .thenReturn(Optional.of(new AppConfig("maintenance", value, Instant.now(), null)));

        assertFalse(appConfigService.isMaintenanceEnabled());

        value.put("enabled", true);
        assertTrue(appConfigService.isMaintenanceEnabled());
    }

    @Test
    void getMaintenanceMessage_readsMessageFromJson() {
        ObjectNode value = objectMapper.createObjectNode();
        value.put("enabled", false);
        value.put("message", "under maintenance soon");
        when(appConfigRepository.findByConfigKey("maintenance"))
                .thenReturn(Optional.of(new AppConfig("maintenance", value, Instant.now(), null)));

        assertEquals("under maintenance soon", appConfigService.getMaintenanceMessage());
    }

    @Test
    void getConfig_returnsStoredJson() {
        ObjectNode value = objectMapper.createObjectNode();
        value.put("enabled", false);
        value.put("message", "hello");
        when(appConfigRepository.findByConfigKey("maintenance"))
                .thenReturn(Optional.of(new AppConfig("maintenance", value, Instant.now(), null)));

        AppConfigEntryDTO entry = appConfigService.getConfig("maintenance");

        assertEquals("maintenance", entry.getKey());
        assertFalse(entry.getValue().get("enabled").asBoolean());
        assertEquals("hello", entry.getValue().get("message").asText());
    }

    @Test
    void getConfig_unknownKey_throwsNotFound() {
        when(appConfigRepository.findByConfigKey("missing")).thenReturn(Optional.empty());

        assertThrows(AppConfigNotFound.class, () -> appConfigService.getConfig("missing"));
    }

    @Test
    void upsertConfig_updatesExisting() {
        ObjectNode existing = objectMapper.createObjectNode();
        existing.put("enabled", false);
        when(appConfigRepository.findByConfigKey("maintenance"))
                .thenReturn(Optional.of(new AppConfig("maintenance", existing, Instant.now(), null)));
        when(appConfigRepository.save(any(AppConfig.class))).thenAnswer(invocation -> invocation.getArgument(0));

        ObjectNode newValue = objectMapper.createObjectNode();
        newValue.put("enabled", true);
        newValue.put("message", "down");
        UUID adminId = UUID.randomUUID();

        AppConfigEntryDTO updated = appConfigService.upsertConfig("maintenance", newValue, adminId);

        ArgumentCaptor<AppConfig> captor = ArgumentCaptor.forClass(AppConfig.class);
        verify(appConfigRepository).save(captor.capture());
        assertTrue(captor.getValue().getConfigValue().get("enabled").asBoolean());
        assertEquals(adminId, updated.getUpdatedBy());
        assertNotNull(updated.getUpdatedAt());
    }

    @Test
    void upsertConfig_createsMissingKey() {
        when(appConfigRepository.findByConfigKey("feature_flags")).thenReturn(Optional.empty());
        when(appConfigRepository.save(any(AppConfig.class))).thenAnswer(invocation -> invocation.getArgument(0));

        ObjectNode value = objectMapper.createObjectNode();
        value.put("darkMode", true);
        UUID adminId = UUID.randomUUID();

        AppConfigEntryDTO created = appConfigService.upsertConfig("feature_flags", value, adminId);

        assertEquals("feature_flags", created.getKey());
        assertTrue(created.getValue().get("darkMode").asBoolean());
        assertEquals(adminId, created.getUpdatedBy());
    }
}
