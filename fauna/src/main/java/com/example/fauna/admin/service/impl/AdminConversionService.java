package com.example.fauna.admin.service;

import com.example.fauna.admin.model.Admin;
import com.example.fauna.admin.model.AdminDTO;

public class AdminConversionService implements IAdminConversionService {
    @Override
    public AdminDTO mapToAdminDTO(Admin admin) {
        if (admin == null) {
            return null;
        }

        return new AdminDTO(
                admin.getAdminId(),
                admin.getUsername(),
                admin.getPassword(),
                admin.getRole()
        );
    }


    @Override
    public Admin mapToAdmin(AdminDTO adminDTO) {
        Admin admin = new Admin();
        admin.setUsername(adminDTO.getUsername());
        admin.setPassword(adminDTO.getPassword());
        admin.setRole(adminDTO.getAdminRole());
        return admin;
    }
}
