package com.example.fauna.repository.user_management;

import com.example.fauna.model.entity.user_management.Media;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.UUID;

@Repository
public interface MediaRepository extends JpaRepository<Media, UUID> {

}
