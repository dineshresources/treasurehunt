package com.treasurehunt.treasurehunt.repository;

import com.treasurehunt.treasurehunt.model.MapPlayer;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDateTime;
import java.util.List;

public interface MapPlayerRepository extends JpaRepository<MapPlayer, Long> {
    List<MapPlayer> findByMapIdAndLastSeenAfter(Long mapId, LocalDateTime since);
    long countByMapIdAndLastSeenAfter(Long mapId, LocalDateTime since);

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("DELETE FROM MapPlayer m WHERE m.mapId = :mapId")
    int deleteAllByMap(@Param("mapId") Long mapId);
}