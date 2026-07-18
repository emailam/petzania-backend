package com.example.fauna.admin.service.impl;

import com.example.fauna.admin.model.entity.Admin;
import com.example.fauna.admin.model.dto.AdminDTO;
import com.example.fauna.admin.service.contract.IAdminConversionService;
import org.springframework.stereotype.Service;

@Service
public class AdminConversionService implements IAdminConversionService {
    @Override
    public AdminDTO mapToAdminDTO(Admin admin) {
        if (admin == null) {
            return null;
        }

        AdminDTO dto = new AdminDTO();
        dto.setAdminId(admin.getAdminId());
        dto.setUsername(admin.getUsername());
        dto.setAdminRole(admin.getRole());
        return dto;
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
