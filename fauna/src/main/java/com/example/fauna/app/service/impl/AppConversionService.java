package com.example.fauna._app.service.impl;

import com.example.fauna._app.model.dto.AppConfigEntryDTO;
import com.example.fauna._app.model.entity.AppConfig;
import com.example.fauna._app.service.contract.IAppConversionService;
import jakarta.transaction.Transactional;
import lombok.AllArgsConstructor;
import org.springframework.stereotype.Service;

@Service
@AllArgsConstructor
@Transactional
public class AppConversionService implements IAppConversionService {
    @Override
    public AppConfigEntryDTO mapToAppConfigEntryDTO(AppConfig config) {
        if (config == null) {
            return null;
        }

        return new AppConfigEntryDTO(
                config.getConfigKey(),
                config.getConfigValue(),
                config.getUpdatedAt(),
                config.getUpdatedBy()
        );
    }
}
