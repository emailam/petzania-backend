package com.example.fauna.service.user_management;

import com.example.fauna.model.dto.admin.AdminDTO;
import com.example.fauna.model.dto.admin.AdminLogoutDTO;
import com.example.fauna.model.dto.admin.LoginAdminDTO;
import com.example.fauna.model.dto.other.TokenDTO;
import com.example.fauna.model.dto.user.ResponseLoginDTO;
import com.example.fauna.model.entity.user_management.Admin;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface IAdminService {
    boolean existsById(UUID adminId);
    Optional<Admin> getAdminById(UUID adminId);
    Admin saveAdmin(Admin admin);
    void deleteById(UUID adminId);
    ResponseLoginDTO login(LoginAdminDTO loginAdminDTO);
    void logout(AdminLogoutDTO adminLogoutDTO);

    TokenDTO refreshToken(String refreshToken);

    List<AdminDTO> getAllAdmins();
}
