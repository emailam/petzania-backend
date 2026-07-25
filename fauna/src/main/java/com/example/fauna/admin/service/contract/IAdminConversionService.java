package com.example.fauna.admin.service.contract;

import com.example.fauna.admin.model.entity.Admin;
import com.example.fauna.admin.model.dto.AdminDTO;

public interface IAdminConversionService {
    public AdminDTO mapToAdminDTO(Admin admin);

    public Admin mapToAdmin(AdminDTO adminDTO);
}
