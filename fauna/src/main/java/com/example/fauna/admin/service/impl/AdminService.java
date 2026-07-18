package com.example.fauna.admin.service.impl;

import com.example.fauna._common.service.impl.JWTService;
import com.example.fauna._common.model.exception.RefreshTokenNotValid;
import com.example.fauna._common.service.impl.RefreshTokenService;
import com.example.fauna._common.model.dto.TokenDTO;
import com.example.fauna.admin.model.dto.AdminDTO;
import com.example.fauna.admin.model.entity.*;
import com.example.fauna.admin.model.misc.*;
import com.example.fauna.admin.model.exception.*;
import com.example.fauna.admin.model.dto.AdminLogoutDTO;
import com.example.fauna.admin.model.dto.AdminResponseLoginDTO;
import com.example.fauna.admin.model.dto.LoginAdminDTO;
import com.example.fauna.admin.repository.AdminRepository;
import com.example.fauna.admin.service.contract.IAdminConversionService;
import com.example.fauna.admin.service.contract.IAdminService;
import com.example.fauna.admin.model.exception.AdminNotFound;
import io.jsonwebtoken.JwtException;
import jakarta.transaction.Transactional;
import lombok.AllArgsConstructor;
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
        String role = "ROLE_" + adminPrincipal.getRole().name();
        String username = adminPrincipal.getUsername();
        TokenDTO tokenDTO = new TokenDTO(jwtService.generateAccessToken(username, role),
                jwtService.generateRefreshToken(username, role));
        return new AdminResponseLoginDTO("Successful login", tokenDTO, adminPrincipal.getAdminId());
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
            return; // expired / malformed token, bad signature - nothing to revoke
        }

        if (role == null || (!role.equals("ROLE_ADMIN") && !role.equals("ROLE_SUPER_ADMIN"))) {
            return; // not an admin refresh token - nothing to revoke
        }

        if (refreshTokenService.isTokenRevoked(refreshToken)) {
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
            throw new AdminUsernameAlreadyExists("Username already exists");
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

        String username;
        String role;
        try {
            username = jwtService.extractEmail(refreshToken);
            role = jwtService.extractRole(refreshToken);
        } catch (JwtException e) {
            throw new RefreshTokenNotValid("Invalid or expired refresh token");
        }

        if (username == null || role == null || jwtService.isTokenExpired(refreshToken)) {
            throw new RefreshTokenNotValid("Invalid or expired refresh token");
        }

        if (adminRepository.findByUsernameIgnoreCase(username).isEmpty()) {
            throw new AdminNotFound("Admin does not exist");
        }

        String newAccessToken = jwtService.generateAccessToken(username, role);
        return new TokenDTO(newAccessToken, refreshToken);
    }
}
