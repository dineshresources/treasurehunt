package com.treasurehunt.treasurehunt.model;

import jakarta.persistence.*;
import java.time.LocalDateTime;

@Entity
@Table(name = "team_messages")
public class TeamMessage {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "team_id", nullable = false)
    private Long teamId;

    @Column(name = "user_id", nullable = false)
    private Long userId;

    @Column(nullable = false, length = 300)
    private String body;

    @Column(nullable = false)
    private LocalDateTime createdAt = LocalDateTime.now();

    public TeamMessage() {}

    public TeamMessage(Long teamId, Long userId, String body) {
        this.teamId = teamId;
        this.userId = userId;
        this.body = body;
    }

    public Long getId() { return id; }
    public Long getTeamId() { return teamId; }
    public Long getUserId() { return userId; }
    public String getBody() { return body; }
    public LocalDateTime getCreatedAt() { return createdAt; }
}