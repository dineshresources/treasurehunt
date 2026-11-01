package com.treasurehunt.treasurehunt.repository;

import com.treasurehunt.treasurehunt.model.MapPlayer;
import org.springframework.data.jpa.repository.JpaRepository;
import java.time.LocalDateTime;
import java.util.List;

public interface MapPlayerRepository extends JpaRepository<MapPlayer, Long> {
    List<MapPlayer> findByMapIdAndLastSeenAfter(Long mapId, LocalDateTime since);
    long countByMapIdAndLastSeenAfter(Long mapId, LocalDateTime since);
}