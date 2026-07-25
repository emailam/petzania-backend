package com.example.fauna.app.controller;

import com.example.fauna._common.annotation.RateLimit;
import com.example.fauna.admin.model.misc.AdminPrincipal;
import com.example.fauna.app.model.dto.AppConfigEntryDTO;
import com.example.fauna.app.service.contract.IAppConfigService;
import com.fasterxml.jackson.databind.JsonNode;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/config")
@RequiredArgsConstructor
@Tag(name = "Config", description = "Public app config read and admin config upsert")
public class AppController {
    private final IAppConfigService appConfigService;

    @Operation(summary = "Get app config by key", description = "Public. Returns the stored JSON value for the key.")
    @GetMapping("/{key}")
    public ResponseEntity<AppConfigEntryDTO> getConfig(@PathVariable("key") String key) {
        return ResponseEntity.ok(appConfigService.getConfig(key));
    }

    @Operation(summary = "Upsert app config by key", description = "Super admin only. Creates or replaces the JSON value for the key.")
    @PutMapping("/{key}")
    @RateLimit
    public ResponseEntity<AppConfigEntryDTO> upsertConfig(@PathVariable("key") String key,
                                                          @RequestBody JsonNode value) {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        AdminPrincipal adminPrincipal = (AdminPrincipal) authentication.getPrincipal();
        return ResponseEntity.ok(appConfigService.upsertConfig(key, value, adminPrincipal.getAdminId()));
    }
}
