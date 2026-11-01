package com.treasurehunt.treasurehunt.model;

import jakarta.persistence.*;

@Entity
@Table(name = "player_scores")
public class PlayerScore {

    @Id
    private Long userId;

    @Column(nullable = false)
    private int totalScore = 0;

    @Column(nullable = false)
    private int treasuresCollected = 0;

    public PlayerScore() {}

    public PlayerScore(Long userId) { this.userId = userId; }

    public Long getUserId() { return userId; }
    public int getTotalScore() { return totalScore; }
    public int getTreasuresCollected() { return treasuresCollected; }

    public void addTreasure(int points) {
        this.totalScore += points;
        this.treasuresCollected += 1;
    }
}