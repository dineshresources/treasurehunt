package com.treasurehunt.treasurehunt.repository;

import com.treasurehunt.treasurehunt.model.Team;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface TeamRepository extends JpaRepository<Team, Long> {
    Optional<Team> findByCode(String code);
    boolean existsByCode(String code);
    List<Team> findByStatus(String status);
}