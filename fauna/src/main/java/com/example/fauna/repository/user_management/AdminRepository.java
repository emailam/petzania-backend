package com.example.fauna.repository.user_management;

import com.example.fauna.model.entity.user_management.Admin;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;
import java.util.UUID;

public interface AdminRepository extends JpaRepository<Admin, UUID> {
    Optional<Admin> findByUsernameIgnoreCase(String username);
}
