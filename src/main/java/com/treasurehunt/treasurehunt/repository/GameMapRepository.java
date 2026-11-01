package com.treasurehunt.treasurehunt.repository;

import com.treasurehunt.treasurehunt.model.GameMap;
import org.springframework.data.jpa.repository.JpaRepository;

public interface GameMapRepository extends JpaRepository<GameMap, Long> {
}