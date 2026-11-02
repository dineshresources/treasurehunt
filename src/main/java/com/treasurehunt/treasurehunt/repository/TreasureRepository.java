package com.treasurehunt.treasurehunt.repository;

import com.treasurehunt.treasurehunt.model.Treasure;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDateTime;
import java.util.List;

public interface TreasureRepository extends JpaRepository<Treasure, Long> {
    List<Treasure> findByMapId(Long mapId);
    List<Treasure> findByMapIdAndWave(Long mapId, int wave);
    long countByMapIdAndCollectedByIsNull(Long mapId);
    long countByMapId(Long mapId);

    // Atomic claim: succeeds (returns 1) only if nobody has collected it yet
    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("UPDATE Treasure t SET t.collectedBy = :userId, t.collectedAt = :now " +
           "WHERE t.id = :id AND t.collectedBy IS NULL")
    int claim(@Param("id") Long id, @Param("userId") Long userId, @Param("now") LocalDateTime now);

    // Respawn all treasures of a map once everything has been collected
    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("UPDATE Treasure t SET t.collectedBy = NULL, t.collectedAt = NULL WHERE t.mapId = :mapId")
    int resetMap(@Param("mapId") Long mapId);

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("DELETE FROM Treasure t WHERE t.mapId = :mapId")
    int deleteAllByMap(@Param("mapId") Long mapId);
}