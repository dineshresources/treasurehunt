package com.treasurehunt.treasurehunt.repository;

import com.treasurehunt.treasurehunt.model.TeamMessage;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;

public interface TeamMessageRepository extends JpaRepository<TeamMessage, Long> {
    List<TeamMessage> findTop100ByTeamIdAndIdGreaterThanOrderByIdAsc(Long teamId, Long id);

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("DELETE FROM TeamMessage m WHERE m.teamId = :teamId")
    int deleteAllByTeam(@Param("teamId") Long teamId);
}