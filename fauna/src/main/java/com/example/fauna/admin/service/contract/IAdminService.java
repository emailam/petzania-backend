package com.example.fauna.admin.service.contract;

import com.example.fauna._common.model.dto.TokenDTO;
import com.example.fauna.admin.model.entity.Admin;
import com.example.fauna.admin.model.dto.AdminDTO;
import com.example.fauna.admin.model.dto.AdminLogoutDTO;
import com.example.fauna.admin.model.dto.LoginAdminDTO;
import com.example.fauna.admin.model.dto.AdminResponseLoginDTO;
import com.example.fauna.admin.model.misc.AdminPrincipal;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface IAdminService {
    AdminResponseLoginDTO login(LoginAdminDTO loginAdminDTO);

    void logout(AdminLogoutDTO adminLogoutDTO, AdminPrincipal principal, String accessToken);

    boolean existsById(UUID adminId);

    Optional<Admin> getAdminById(UUID adminId);

    List<AdminDTO> getAllAdmins();

    Admin saveAdmin(Admin admin);

    void deleteById(UUID adminId, UUID currentAdminId);

    TokenDTO refreshToken(String refreshToken);
}
