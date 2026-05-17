package com.example.registrationmodule.repository.user_management;

import com.example.registrationmodule.model.entity.user_management.Pet;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.UUID;

@Repository
public interface PetRepository  extends JpaRepository<Pet, UUID> {
    List<Pet> findByUser_UserId(UUID userId);
}
