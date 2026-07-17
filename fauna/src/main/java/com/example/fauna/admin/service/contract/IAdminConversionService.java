package com.example.fauna.admin.service;

import com.example.fauna.admin.model.Admin;
import com.example.fauna.admin.model.AdminDTO;

public interface IAdminConversionService {
    public AdminDTO mapToAdminDTO(Admin admin);

    public Admin mapToAdmin(AdminDTO adminDTO);
}
