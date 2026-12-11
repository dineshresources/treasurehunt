package com.treasurehunt.treasurehunt.model;

import jakarta.persistence.*;
import java.time.LocalDateTime;

@Entity
@Table(name = "team_members", uniqueConstraints = @UniqueConstraint(columnNames = {"user_id"}))
public class TeamMember {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "team_id", nullable = false)
    private Long teamId;

    // one team at a time per user
    @Column(name = "user_id", nullable = false)
    private Long userId;

    // 0 = none, 1 = Red, 2 = Blue (only used in squad games)
    @Column(nullable = false)
    private int squad = 0;

    @Column(nullable = false)
    private LocalDateTime joinedAt = LocalDateTime.now();

    public TeamMember() {}

    public TeamMember(Long teamId, Long userId) {
        this.teamId = teamId;
        this.userId = userId;
    }

    public Long getId() { return id; }
    public Long getTeamId() { return teamId; }
    public Long getUserId() { return userId; }
    public int getSquad() { return squad; }
    public void setSquad(int squad) { this.squad = squad; }
    public LocalDateTime getJoinedAt() { return joinedAt; }
}