package com.example.fauna.model.entity.principal;

import com.example.fauna.model.entity.user_management.Admin;
import com.example.fauna.model.enumeration.AdminRole;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.userdetails.UserDetails;

import java.util.Collection;
import java.util.Collections;
import java.util.UUID;

public class AdminPrincipal implements UserDetails {

    private Admin admin;
    private GrantedAuthority grantedAuthority;

    public AdminPrincipal(Admin admin) {
        this.admin = admin;
    }

    public void setGrantedAuthority(GrantedAuthority grantedAuthority){
        this.grantedAuthority = grantedAuthority;
    }

    @Override
    public Collection<? extends GrantedAuthority> getAuthorities() {
        if(grantedAuthority == null){
            return Collections.singleton(new SimpleGrantedAuthority("NONE"));
        }
        return Collections.singleton(grantedAuthority);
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
