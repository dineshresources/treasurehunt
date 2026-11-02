package com.treasurehunt.treasurehunt.model;

import jakarta.persistence.*;
import java.time.LocalDateTime;

@Entity
@Table(name = "teams")
public class Team {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, unique = true, length = 8)
    private String code;

    @Column(nullable = false)
    private Long leaderId;

    @Column(nullable = false)
    private LocalDateTime createdAt = LocalDateTime.now();

    @Column(nullable = false)
    private LocalDateTime codeExpiresAt;

    // LOBBY or PLAYING
    @Column(nullable = false, length = 10)
    private String status = "LOBBY";

    // the private copy of the map while a game is running
    private Long gameMapId;

    @Column(nullable = false)
    private boolean squadMode = false;

    @Column(columnDefinition = "TEXT")
    private String lastResult;

    @Column(nullable = false, columnDefinition = "int default 150")
    private int durationSeconds = 150;

    @Column(nullable = false, columnDefinition = "int default 1")
    private int waves = 1;

    @Column(columnDefinition = "TEXT")
    private String lastResultData;

    private LocalDateTime endsAt;

    public Team() {}

    public Long getId() { return id; }
    public String getCode() { return code; }
    public void setCode(String code) { this.code = code; }
    public Long getLeaderId() { return leaderId; }
    public void setLeaderId(Long leaderId) { this.leaderId = leaderId; }
    public LocalDateTime getCreatedAt() { return createdAt; }
    public LocalDateTime getCodeExpiresAt() { return codeExpiresAt; }
    public void setCodeExpiresAt(LocalDateTime codeExpiresAt) { this.codeExpiresAt = codeExpiresAt; }
    public String getStatus() { return status; }
    public void setStatus(String status) { this.status = status; }
    public Long getGameMapId() { return gameMapId; }
    public void setGameMapId(Long gameMapId) { this.gameMapId = gameMapId; }
    public boolean isSquadMode() { return squadMode; }
    public void setSquadMode(boolean squadMode) { this.squadMode = squadMode; }
    public String getLastResult() { return lastResult; }
    public void setLastResult(String lastResult) { this.lastResult = lastResult; }
    public int getDurationSeconds() { return durationSeconds; }
    public void setDurationSeconds(int durationSeconds) { this.durationSeconds = durationSeconds; }
    public LocalDateTime getEndsAt() { return endsAt; }
    public void setEndsAt(LocalDateTime endsAt) { this.endsAt = endsAt; }
    public int getWaves() { return waves; }
    public void setWaves(int waves) { this.waves = waves; }
    public String getLastResultData() { return lastResultData; }
    public void setLastResultData(String lastResultData) { this.lastResultData = lastResultData; }
}