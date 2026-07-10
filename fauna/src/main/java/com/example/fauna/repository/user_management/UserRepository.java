package com.example.fauna.repository.user_management;

import com.example.fauna.model.entity.user_management.User;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Optional;
import java.util.UUID;

public interface UserRepository extends JpaRepository<User, UUID> {
    Optional<User> findByEmailIgnoreCase(String email);

    @Query("SELECT u FROM User u WHERE " +
            "NOT EXISTS (" +
            "    SELECT b FROM Block b WHERE " +
            "    (b.blocker.userId = :currentUserId AND b.blocked.userId = u.userId) " +
            "    OR (b.blocker.userId = u.userId AND b.blocked.userId = :currentUserId)" +
            ")")
    Page<User> findAllExcludingBlocked(@Param("currentUserId") UUID currentUserId, Pageable pageable);


    @Query("SELECT u FROM User u WHERE " +
            "LOWER(u.username) LIKE LOWER(CONCAT(:prefix, '%')) " +
            "AND NOT EXISTS (" +
            "    SELECT b FROM Block b WHERE " +
            "    (b.blocker.userId = :currentUserId AND b.blocked.userId = u.userId) " +
            "    OR (b.blocker.userId = u.userId AND b.blocked.userId = :currentUserId)" +
            ")")
    Page<User> findByUsernameStartingWithIgnoreCaseExcludingBlocked(
            @Param("prefix") String prefix,
            @Param("currentUserId") UUID currentUserId,
            Pageable pageable
    );

    void deleteByEmail(String email);

    // Bypass @SQLRestriction: a soft-deleted account still reserves its username/email,
    // so re-registration with the same credentials must be blocked.
    @Query(value = "SELECT EXISTS(SELECT 1 FROM users WHERE LOWER(username) = LOWER(:username))", nativeQuery = true)
    boolean existsByUsernameIncludingDeleted(@Param("username") String username);

    @Query(value = "SELECT EXISTS(SELECT 1 FROM users WHERE LOWER(email) = LOWER(:email))", nativeQuery = true)
    boolean existsByEmailIncludingDeleted(@Param("email") String email);

    boolean existsByProfilePictureMediaId(UUID profilePictureMediaId);
}