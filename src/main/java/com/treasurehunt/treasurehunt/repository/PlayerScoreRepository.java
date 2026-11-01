package com.treasurehunt.treasurehunt.repository;

import com.treasurehunt.treasurehunt.model.PlayerScore;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;

public interface PlayerScoreRepository extends JpaRepository<PlayerScore, Long> {

    // Atomic increment in the database, so concurrent updates never lose points
    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("UPDATE PlayerScore s SET s.totalScore = s.totalScore + :points, " +
           "s.treasuresCollected = s.treasuresCollected + 1 WHERE s.userId = :userId")
    int addPoints(@Param("userId") Long userId, @Param("points") int points);

    // Leaderboard order: highest score first, ties broken by more treasures, then older account
    List<PlayerScore> findAllByOrderByTotalScoreDescTreasuresCollectedDescUserIdAsc();
}