package com.example.fauna.app.service.contract;

import com.example.fauna.app.model.dto.AppConfigEntryDTO;
import com.example.fauna.app.model.entity.AppConfig;

public interface IAppConversionService {
    AppConfigEntryDTO mapToAppConfigEntryDTO(AppConfig config);
}
