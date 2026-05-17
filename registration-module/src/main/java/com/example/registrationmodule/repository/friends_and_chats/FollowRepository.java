package com.example.registrationmodule.repository.friends_and_chats;

import com.example.registrationmodule.model.entity.friends_and_chats.Follow;
import com.example.registrationmodule.model.entity.user_management.User;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface FollowRepository extends JpaRepository<Follow, UUID> {
    boolean existsByFollowerAndFollowed(User follower, User followed);

    Optional<Follow> findByFollowerAndFollowed(User follower, User followed);

    void deleteByFollowerAndFollowed(User follower, User followed);

    Page<Follow> findFollowsByFollower(User follower, Pageable pageable);

    @Query("select f.followed.userId from Follow f where f.follower.userId = :followerUserId")
    List<UUID> findFollowed_UserIdByFollower_UserId(@Param("followerUserId") UUID followerUserId);
    @Query("select f.follower.userId from Follow f where f.followed.userId = :followedUserId")
    List<UUID> findFollower_UserIdByFollowed_UserId(@Param("followedUserId") UUID followedUserId);
    Page<Follow> findFollowsByFollowed(User followed, Pageable pageable);
    int countByFollower(User follower);
    int countByFollowed(User followed);
}
