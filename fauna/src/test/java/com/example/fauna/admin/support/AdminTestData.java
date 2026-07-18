package com.example.fauna.admin.support;

import com.example.fauna.admin.model.entity.Admin;
import com.example.fauna.admin.model.enums.AdminRole;

public final class AdminTestData {
    private AdminTestData() {
    }

    public static Admin createAdmin(String username) {
        return Admin.builder()
                .username(username)
                .password("Password123#")
                .role(AdminRole.ADMIN)
                .build();
    }

    public static Admin createSuperAdmin(String username) {
        return Admin.builder()
                .username(username)
                .password("Password123#")
                .role(AdminRole.SUPER_ADMIN)
                .build();
    }
}
