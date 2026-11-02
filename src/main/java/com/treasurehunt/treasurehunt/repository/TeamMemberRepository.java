package com.treasurehunt.treasurehunt.repository;

import com.treasurehunt.treasurehunt.model.TeamMember;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

public interface TeamMemberRepository extends JpaRepository<TeamMember, Long> {
    Optional<TeamMember> findByUserId(Long userId);
    List<TeamMember> findByTeamIdOrderByIdAsc(Long teamId);
    long countByTeamId(Long teamId);

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("DELETE FROM TeamMember m WHERE m.teamId = :teamId")
    int deleteAllByTeam(@Param("teamId") Long teamId);
}