package com.example.registrationmodule.repository.friends_and_chats;

import com.example.registrationmodule.model.entity.friends_and_chats.Block;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import com.example.registrationmodule.model.entity.user_management.User;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface BlockRepository extends JpaRepository<Block, UUID> {
    boolean existsByBlocker_UserIdAndBlocked_UserId(UUID blockerId, UUID blockedId);
    void deleteByBlocker_UserIdAndBlocked_UserId(UUID blockerId, UUID blockedId);
    boolean existsByBlockerAndBlocked(User blocker, User blocked);
    Optional<Block> findByBlockerAndBlocked(User blocker, User blocked);
    List<Block> findByBlocker(User blocker);
    List<Block> findByBlockerUserId(UUID userId);
    List<Block> findByBlockedUserId(UUID userId);
    void deleteByBlockerAndBlocked(User blocker, User blocked);
    Page<Block> findBlocksByBlocker(User blocker, Pageable pageable);
    int countByBlocker(User blocker);
}

