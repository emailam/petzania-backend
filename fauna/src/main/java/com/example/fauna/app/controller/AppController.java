package com.example.fauna._app.controller;

import com.example.fauna._app.model.dto.AppStatusDTO;
import com.example.fauna._app.service.contract.IAppConfigService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("api/status")
@RequiredArgsConstructor
@Tag(name = "Status", description = "Public app status endpoints")
public class AppController {
    private final IAppConfigService appConfigService;

    @Operation(summary = "Get app status", description = "Returns maintenance state." +
            " Called by the frontend on app launch to decide whether to show the maintenance screen.")
    @GetMapping
    public ResponseEntity<AppStatusDTO> getAppStatus() {
        return ResponseEntity.ok(appConfigService.getAppStatus());
    }
}
