package com.treasurehunt.treasurehunt.repository;

import com.treasurehunt.treasurehunt.model.GameMap;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDateTime;
import java.util.List;

public interface GameMapRepository extends JpaRepository<GameMap, Long> {
    List<GameMap> findByTeamIdIsNull();

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("UPDATE GameMap m SET m.roundEndsAt = :t WHERE m.id = :id")
    int setRoundEnd(@Param("id") Long id, @Param("t") LocalDateTime t);

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("UPDATE GameMap m SET m.roundEndsAt = :t, m.lastRound = :summary, m.roundNo = m.roundNo + 1 WHERE m.id = :id")
    int updateRound(@Param("id") Long id, @Param("t") LocalDateTime t, @Param("summary") String summary);

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("UPDATE GameMap m SET m.waveNo = :n WHERE m.id = :id")
    int setWave(@Param("id") Long id, @Param("n") int n);
}