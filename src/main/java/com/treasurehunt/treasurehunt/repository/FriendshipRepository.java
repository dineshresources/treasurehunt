package com.treasurehunt.treasurehunt.repository;

import com.treasurehunt.treasurehunt.model.Friendship;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

public interface FriendshipRepository extends JpaRepository<Friendship, Long> {

    Optional<Friendship> findByRequesterIdAndReceiverId(Long requesterId, Long receiverId);

    List<Friendship> findByReceiverIdAndStatus(Long receiverId, Friendship.Status status);

    List<Friendship> findByRequesterIdAndStatus(Long requesterId, Friendship.Status status);

    @Query("SELECT f FROM Friendship f WHERE f.status = :status " +
           "AND (f.requesterId = :userId OR f.receiverId = :userId)")
    List<Friendship> findAllInvolving(@Param("userId") Long userId,
                                      @Param("status") Friendship.Status status);
}