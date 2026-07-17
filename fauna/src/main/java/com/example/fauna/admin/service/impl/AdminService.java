package com.example.fauna.admin.service;

import com.example.fauna._common.service.impl.JWTService;
import com.example.fauna._common.model.exception.RefreshTokenNotValid;
import com.example.fauna._common.service.impl.RefreshTokenService;
import com.example.fauna._common.model.dto.TokenDTO;
import com.example.fauna.admin.model.*;
import com.example.fauna.admin.model.dto.AdminResponseLoginDTO;
import com.example.fauna.admin.repository.AdminRepository;
import com.example.fauna.user.model.dto.login.UserResponseLoginDTO;
import com.example.fauna.user.model.exception.UserUsernameAlreadyExists;
import io.jsonwebtoken.JwtException;
import jakarta.transaction.Transactional;
import lombok.AllArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.stream.Collectors;

@Service
@AllArgsConstructor
@Transactional
@Slf4j
public class AdminService implements IAdminService {
    private final AdminRepository adminRepository;
    private final AuthenticationManager authenticationManager;
    private final JWTService jwtService;
    private final RefreshTokenService refreshTokenService;
    private final BCryptPasswordEncoder passwordEncoder = new BCryptPasswordEncoder(12);
    private final IAdminConversionService adminConversionService;

    @Override
    public AdminResponseLoginDTO login(LoginAdminDTO loginAdminDTO) {
        Authentication authentication = authenticationManager
                .authenticate(new UsernamePasswordAuthenticationToken(loginAdminDTO.getUsername(), loginAdminDTO.getPassword()));
        AdminPrincipal adminPrincipal = (AdminPrincipal) authentication.getPrincipal();
        AdminRole adminRole = adminPrincipal.getRole();
        if (authentication.isAuthenticated()) {
            String role;
            if (adminRole == AdminRole.SUPER_ADMIN) {
                role = "ROLE_SUPER_ADMIN";
            } else {
                role = "ROLE_ADMIN";
            }
            String message = "Successful login";
            TokenDTO tokenDTO = new TokenDTO(jwtService.generateAccessToken(loginAdminDTO.getUsername(), role),
                    jwtService.generateRefreshToken(loginAdminDTO.getUsername(), role));
            UUID adminId = adminPrincipal.getAdminId();
            return new AdminResponseLoginDTO(message, tokenDTO, adminId);
        } else {
            throw new AdminNotFound("Email or password is incorrect");
        }
    }

    @Override
    public void logout(AdminLogoutDTO adminLogoutDTO) {
        String refreshToken = adminLogoutDTO.getRefreshToken();
        String username = adminLogoutDTO.getUsername();
        if(refreshToken == null || refreshToken.isBlank()) {
            throw new RefreshTokenNotValid("There is no refresh token sent");
        }

        String role;
        try{
            role = jwtService.extractRole(refreshToken);
        } catch(JwtException e){
            log.info("Admin logout skipped: invalid/expired token, user={}", username);
            return; // expired / malformed token, bad signature - nothing to revoke
        }

        if (role == null || (!role.equals("ROLE_ADMIN") && !role.equals("ROLE_SUPER_ADMIN"))) {
            log.info("Admin logout skipped: non-admin role={} user={}", role, username);
            return; // not an admin refresh token - nothing to revoke bro
        }

        if (refreshTokenService.isTokenRevoked(refreshToken)) {
            log.info("Admin logout skipped: already revoked user={}", username);
            return; // idempotent
        }

        // save the revoked token in the database
        refreshTokenService.saveToken(refreshToken);
    }
    @Override
    public boolean existsById(UUID adminId) {
        return adminRepository.existsById(adminId);
    }

    @Override
    public Optional<Admin> getAdminById(UUID adminId) {
        return adminRepository.findById(adminId);
    }

    @Override
    public List<AdminDTO> getAllAdmins() {
        List<Admin> admins = adminRepository.findAll();
        return admins.stream()
                .map(adminConversionService::mapToAdminDTO)
                .collect(Collectors.toList());
    }


    @Override
    public Admin saveAdmin(Admin admin) {
        if (adminRepository.findByUsernameIgnoreCase(admin.getUsername()).isPresent()) {
            throw new UserUsernameAlreadyExists("Username already exists");
        }
        admin.setPassword(passwordEncoder.encode(admin.getPassword()));
        return adminRepository.save(admin);
    }

    @Override
    public void deleteById(UUID adminId) {
        if (!adminRepository.existsById(adminId)) {
            throw new AdminNotFound("Admin not found with ID: " + adminId);
        }
        adminRepository.deleteById(adminId);
    }

    @Override
    public TokenDTO refreshToken(String refreshToken) {
        if (refreshToken == null || refreshToken.isBlank()) {
            throw new RefreshTokenNotValid("There is no refresh token sent");
        }

        if (refreshTokenService.isTokenRevoked(refreshToken)) {
            throw new RefreshTokenNotValid("The refresh token is invalid");
        }

        String username = jwtService.extractEmail(refreshToken);
        String role = jwtService.extractRole(refreshToken);
        boolean isExpired = jwtService.isTokenExpired(refreshToken);

        if (username == null || role == null || isExpired) {
            throw new RefreshTokenNotValid("Invalid or expired refresh token");
        }

        if (adminRepository.findByUsernameIgnoreCase(username).isEmpty()) {
            throw new AdminNotFound("Admin does not exist");
        }

        String newAccessToken = jwtService.generateAccessToken(username, role);
        return new TokenDTO(newAccessToken, refreshToken);
    }
}
