package com.example.fauna.controller.user_management;

import com.example.fauna.annotation.RateLimit;
import com.example.fauna.exception.admin.AdminNotFound;
import com.example.fauna.model.dto.admin.AdminDTO;
import com.example.fauna.model.dto.admin.AdminLogoutDTO;
import com.example.fauna.model.dto.admin.LoginAdminDTO;
import com.example.fauna.model.dto.config.AppConfigEntryDTO;
import com.example.fauna.model.dto.other.RefreshTokenDTO;
import com.example.fauna.model.dto.other.TokenDTO;
import com.example.fauna.model.dto.user.ResponseLoginDTO;
import com.example.fauna.model.entity.principal.AdminPrincipal;
import com.example.fauna.model.entity.user_management.Admin;
import com.example.fauna.service.config.IAppConfigService;
import com.example.fauna.service.user_management.IAdminService;
import com.example.fauna.service.IDTOConversionService;
import com.fasterxml.jackson.databind.JsonNode;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.AllArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.UUID;

@AllArgsConstructor
@RestController
@RequestMapping("api")
@Tag(name = "Admin", description = "Endpoints for admin management and authentication")
@Slf4j
public class AdminController {
    private final IAdminService adminService;
    private final IDTOConversionService dtoConversionService;
    private final IAppConfigService appConfigService;


    @Operation(summary = "Refresh access token using a refresh token")
    @PostMapping("/admin/refresh-token")
    public ResponseEntity<TokenDTO> refreshToken(@RequestBody RefreshTokenDTO refreshTokenDTO){
        return ResponseEntity.status(HttpStatus.OK).body(adminService.refreshToken(refreshTokenDTO.getRefreshToken()));
    }

    @Operation(summary = "Admin login and generate tokens")
    @PostMapping("/admin/login")
    public ResponseEntity<ResponseLoginDTO> login(@RequestBody @Valid LoginAdminDTO loginAdminDTO) {
        ResponseLoginDTO token = adminService.login(loginAdminDTO);
        return ResponseEntity.status(HttpStatus.OK).body(token);
    }

    @Operation(summary = "Admin logout and invalidate refresh token")
    @PostMapping("/admin/logout")
    @RateLimit
    public ResponseEntity<String> logout(@RequestBody @Valid AdminLogoutDTO adminLogoutDTO) {
        adminService.logout(adminLogoutDTO);
        return ResponseEntity.ok("Admin logged out successfully");
    }

    @Operation(summary = "Create a new admin account")
    @PostMapping(path = "/admin/create")
    @RateLimit
    public ResponseEntity<AdminDTO> createAdmin(@RequestBody @Valid AdminDTO adminDto) {
        Admin admin = dtoConversionService.mapToAdmin(adminDto);
        Admin createdAdmin = adminService.saveAdmin(admin);
        log.info("Admin: {}", admin);
        return new ResponseEntity<>(
                dtoConversionService.mapToAdminDTO(createdAdmin),
                HttpStatus.CREATED
        );
    }

    @Operation(summary = "Get an admin by ID")
    @GetMapping(path = "/admin/{id}")
    @RateLimit
    public ResponseEntity<AdminDTO> getAdminById(@PathVariable("id") UUID adminId) {
        Admin admin = adminService.getAdminById(adminId)
                .orElseThrow(() -> new AdminNotFound("Admin not found with ID: " + adminId));
        AdminDTO adminDto = dtoConversionService.mapToAdminDTO(admin);
        return new ResponseEntity<>(adminDto, HttpStatus.OK);
    }

    @Operation(summary = "Retrieve all admins")
    @GetMapping(path = "/admin/get-all")
    @RateLimit
    public ResponseEntity<List<AdminDTO>> getAllAdmins(){
        return ResponseEntity.ok(adminService.getAllAdmins());
    }

    @Operation(summary = "Delete an admin by ID")
    @DeleteMapping("/admin/delete/{id}")
    @RateLimit
    public ResponseEntity<Void> deleteAdminById(@PathVariable("id") UUID adminId) {
        if (!adminService.existsById(adminId)) {
            throw new AdminNotFound("Admin not found with ID: " + adminId);
        }
        adminService.deleteById(adminId);
        return ResponseEntity.noContent().build();
    }

    @Operation(
            summary = "Get app config by key",
            description = "Returns one app config entry by key. The value is JSON and its shape depends on the key."
    )
    @GetMapping("/admin/config/{key}")
    @RateLimit
    public ResponseEntity<AppConfigEntryDTO> getAppConfig(@PathVariable("key") String key) {
        return ResponseEntity.ok(appConfigService.getConfig(key));
    }

    @Operation(
            summary = "Update app config by key",
            description = "Updates the JSON value for a config key. Super admin only. ex: For maintenance, send {\"enabled\": true, \"message\": \"...\"}."
    )
    @PutMapping("/admin/config/{key}")
    @RateLimit
    public ResponseEntity<AppConfigEntryDTO> updateAppConfig(@PathVariable("key") String key,
                                                             @RequestBody JsonNode value) {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        AdminPrincipal adminPrincipal = (AdminPrincipal) authentication.getPrincipal();
        return ResponseEntity.ok(appConfigService.updateConfig(key, value, adminPrincipal.getAdminId()));
    }
}
