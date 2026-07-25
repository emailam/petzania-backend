package com.example.fauna.admin.model.misc;

import com.example.fauna.admin.model.entity.Admin;
import com.example.fauna.admin.model.enums.AdminRole;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.userdetails.UserDetails;

import java.util.Collection;
import java.util.Collections;
import java.util.UUID;

public class AdminPrincipal implements UserDetails {

    private Admin admin;

    public AdminPrincipal(Admin admin) {
        this.admin = admin;
    }

    @Override
    public Collection<? extends GrantedAuthority> getAuthorities() {
        return Collections.singleton(
                new SimpleGrantedAuthority("ROLE_" + admin.getRole().name())
        );
    }

    @Override
    public String getPassword() {
        return admin.getPassword();
    }

    @Override
    public String getUsername() {
        return admin.getUsername();
    }

    public UUID getAdminId() {
        return admin.getAdminId();
    }

    public AdminRole getRole() {
        return admin.getRole();
    }
}
