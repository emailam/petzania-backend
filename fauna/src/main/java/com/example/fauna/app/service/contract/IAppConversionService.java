package com.example.fauna._app.service.contract;

import com.example.fauna._app.model.dto.AppConfigEntryDTO;
import com.example.fauna._app.model.entity.AppConfig;

public interface IAppConversionService {
    AppConfigEntryDTO mapToAppConfigEntryDTO(AppConfig config);
}
