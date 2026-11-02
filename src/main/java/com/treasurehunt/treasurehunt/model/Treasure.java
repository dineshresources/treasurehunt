package com.treasurehunt.treasurehunt.model;

import jakarta.persistence.*;
import java.time.LocalDateTime;

@Entity
@Table(name = "treasures")
public class Treasure {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false)
    private Long mapId;

    @Column(nullable = false, length = 40)
    private String name;

    @Column(nullable = false, length = 10)
    private String emoji;

    @Column(nullable = false)
    private int points;

    @Column(nullable = false)
    private int x;

    @Column(nullable = false)
    private int y;

    @Column(nullable = false)
    private int depth = 0;

    @Column(nullable = false, columnDefinition = "int default 1")
    private int wave = 1;

    // null until someone collects it
    private Long collectedBy;
    private LocalDateTime collectedAt;

    public Treasure() {}

    public Treasure(Long mapId, String name, String emoji, int points, int x, int y) {
        this.mapId = mapId;
        this.name = name;
        this.emoji = emoji;
        this.points = points;
        this.x = x;
        this.y = y;
    }

    public Treasure(Long mapId, String name, String emoji, int points, int x, int y, int depth) {
        this(mapId, name, emoji, points, x, y);
        this.depth = depth;
    }

    public Long getId() { return id; }
    public Long getMapId() { return mapId; }
    public String getName() { return name; }
    public String getEmoji() { return emoji; }
    public int getPoints() { return points; }
    public int getX() { return x; }
    public int getY() { return y; }
    public Long getCollectedBy() { return collectedBy; }
    public void setCollectedBy(Long collectedBy) { this.collectedBy = collectedBy; }
    public LocalDateTime getCollectedAt() { return collectedAt; }
    public void setCollectedAt(LocalDateTime collectedAt) { this.collectedAt = collectedAt; }
    public int getDepth() { return depth; }
    public int getWave() { return wave; }
    public void setWave(int wave) { this.wave = wave; }
}