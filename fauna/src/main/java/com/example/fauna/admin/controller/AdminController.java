package com.example.fauna.admin.controller;

import com.example.fauna._common.annotation.RateLimit;
import com.example.fauna._common.model.dto.RefreshTokenDTO;
import com.example.fauna._common.model.dto.TokenDTO;
import com.example.fauna._common.model.exception.UserAccessDenied;
import com.example.fauna.admin.model.dto.AdminDTO;
import com.example.fauna.admin.model.dto.AdminLogoutDTO;
import com.example.fauna.admin.model.dto.AdminResponseLoginDTO;
import com.example.fauna.admin.model.dto.LoginAdminDTO;
import com.example.fauna.admin.model.entity.Admin;
import com.example.fauna.admin.model.exception.AdminNotFound;
import com.example.fauna.admin.model.misc.AdminPrincipal;
import com.example.fauna.admin.service.contract.IAdminConversionService;
import com.example.fauna.admin.service.contract.IAdminService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.AllArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.UUID;

import static com.example.fauna._common.constant.CommonConstants.AUTHORIZATION_HEADER;
import static com.example.fauna._common.constant.CommonConstants.PUBLIC_AUTH_RATE_LIMIT_DURATION_SECONDS;
import static com.example.fauna._common.constant.CommonConstants.PUBLIC_AUTH_RATE_LIMIT_REQUESTS;
import static com.example.fauna._common.constant.CommonConstants.STARTING_WITH_STRING;
import static com.example.fauna._common.constant.CommonConstants.START_INDEX;

@AllArgsConstructor
@RestController
@RequestMapping("/api/admin")
@Tag(name = "Admin", description = "Endpoints for admin management and authentication")
public class AdminController {
    private final IAdminService adminService;
    private final IAdminConversionService adminConversionService;

    @Operation(summary = "Admin login and generate tokens")
    @PostMapping("/login")
    @RateLimit(requests = PUBLIC_AUTH_RATE_LIMIT_REQUESTS, duration = PUBLIC_AUTH_RATE_LIMIT_DURATION_SECONDS, useClientIp = true)
    public ResponseEntity<AdminResponseLoginDTO> login(@RequestBody @Valid LoginAdminDTO loginAdminDTO) {
        AdminResponseLoginDTO token = adminService.login(loginAdminDTO);
        return ResponseEntity.status(HttpStatus.OK).body(token);
    }


    @Operation(summary = "Admin logout and invalidate tokens")
    @PostMapping("/logout")
    @RateLimit
    public ResponseEntity<String> logout(
            @RequestBody @Valid AdminLogoutDTO adminLogoutDTO,
            @RequestHeader(value = AUTHORIZATION_HEADER, required = false) String authorization) {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (!(authentication.getPrincipal() instanceof AdminPrincipal principal)) {
            throw new UserAccessDenied("Only an authenticated admin can logout");
        }
        adminService.logout(adminLogoutDTO, principal, extractBearerToken(authorization));
        return ResponseEntity.ok("Admin logged out successfully");
    }

    private static String extractBearerToken(String authorization) {
        if (authorization == null || !authorization.startsWith(STARTING_WITH_STRING)) {
            return null;
        }
        return authorization.substring(START_INDEX);
    }


    @Operation(summary = "Get an admin by ID")
    @GetMapping(path = "/{id}")
    @RateLimit
    public ResponseEntity<AdminDTO> getAdminById(@PathVariable("id") UUID adminId) {
        Admin admin = adminService.getAdminById(adminId)
                .orElseThrow(() -> new AdminNotFound("Admin not found with ID: " + adminId));
        AdminDTO adminDto = adminConversionService.mapToAdminDTO(admin);
        return new ResponseEntity<>(adminDto, HttpStatus.OK);
    }


    @Operation(summary = "Retrieve all admins")
    @GetMapping(path = "/get-all")
    @RateLimit
    public ResponseEntity<List<AdminDTO>> getAllAdmins(){
        return ResponseEntity.ok(adminService.getAllAdmins());
    }


    @Operation(summary = "Create a new admin account")
    @PostMapping(path = "/create")
    @RateLimit
    public ResponseEntity<AdminDTO> createAdmin(@RequestBody @Valid AdminDTO adminDto) {
        Admin admin = adminConversionService.mapToAdmin(adminDto);
        Admin createdAdmin = adminService.saveAdmin(admin);
        return new ResponseEntity<>(
                adminConversionService.mapToAdminDTO(createdAdmin),
                HttpStatus.CREATED
        );
    }


    @Operation(summary = "Delete an admin by ID")
    @DeleteMapping("/delete/{id}")
    @RateLimit
    public ResponseEntity<Void> deleteAdminById(@PathVariable("id") UUID adminId) {
        AdminPrincipal principal = (AdminPrincipal) SecurityContextHolder.getContext().getAuthentication().getPrincipal();
        adminService.deleteById(adminId, principal.getAdminId());
        return ResponseEntity.noContent().build();
    }


    @Operation(summary = "Refresh access token using a refresh token")
    @PostMapping("/refresh-token")
    @RateLimit(requests = PUBLIC_AUTH_RATE_LIMIT_REQUESTS, duration = PUBLIC_AUTH_RATE_LIMIT_DURATION_SECONDS, useClientIp = true)
    public ResponseEntity<TokenDTO> refreshToken(@RequestBody RefreshTokenDTO refreshTokenDTO){
        return ResponseEntity.status(HttpStatus.OK).body(adminService.refreshToken(refreshTokenDTO.getRefreshToken()));
    }
}
