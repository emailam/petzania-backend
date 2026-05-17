package com.example.registrationmodule.repository.friends_and_chats;

import com.example.registrationmodule.model.entity.friends_and_chats.Friendship;
import com.example.registrationmodule.model.entity.user_management.User;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface FriendshipRepository extends JpaRepository<Friendship, UUID> {
    boolean existsByUser1AndUser2(User user1, User user2);

    void deleteByUser1AndUser2(User user1, User user2);

    @Query("SELECT f FROM Friendship f " +
            "WHERE f.user1.userId = :userId OR f.user2.userId = :userId")
    Page<Friendship> findFriendsByUserId(UUID userId, Pageable pageable);

    @Query("SELECT COUNT(f) FROM Friendship f " +
            "WHERE f.user1.userId = :userId OR f.user2.userId = :userId")
    int countFriendsByUserId(UUID userId);

    @Query("select f.user2.userId from Friendship f where f.user1.userId = :user1Id")
    List<UUID> findUser2_UserIdByUser1_UserId(@Param("user1Id") UUID user1Id);

    @Query("select f.user1.userId from Friendship f where f.user2.userId = :user2Id")
    List<UUID> findUser1_UserIdByUser2_UserId(@Param("user2Id") UUID user2Id);

    Optional<Friendship> findByUser1AndUser2(User user, User friend);
}
