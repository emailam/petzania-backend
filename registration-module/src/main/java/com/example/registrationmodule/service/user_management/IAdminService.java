package com.example.registrationmodule.service.user_management;

import com.example.registrationmodule.model.dto.admin.AdminDTO;
import com.example.registrationmodule.model.dto.admin.AdminLogoutDTO;
import com.example.registrationmodule.model.dto.admin.LoginAdminDTO;
import com.example.registrationmodule.model.dto.other.TokenDTO;
import com.example.registrationmodule.model.dto.user.ResponseLoginDTO;
import com.example.registrationmodule.model.entity.user_management.Admin;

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
