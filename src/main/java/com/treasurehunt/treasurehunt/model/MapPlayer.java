package com.treasurehunt.treasurehunt.model;

import jakarta.persistence.*;
import java.time.LocalDateTime;

@Entity
@Table(name = "map_players")
public class MapPlayer {

    // one row per user: a player can be on only one map at a time
    @Id
    private Long userId;

    @Column(nullable = false)
    private Long mapId;

    @Column(nullable = false)
    private int posX;

    @Column(nullable = false)
    private int posY;

    @Column(nullable = false)
    private LocalDateTime lastSeen = LocalDateTime.now();
    
    @Column(nullable = false)
    private boolean onBoat = false;

    @Column(nullable = false)
    private int depth = 0;      // 0 = outside, 1 = underground

    public int getDepth() { return depth; }
    public void setDepth(int depth) { this.depth = depth; }

    public boolean isOnBoat() { return onBoat; }
    public void setOnBoat(boolean onBoat) { this.onBoat = onBoat; }

    public MapPlayer() {}

    public MapPlayer(Long userId, Long mapId, int posX, int posY) {
        this.userId = userId;
        this.mapId = mapId;
        this.posX = posX;
        this.posY = posY;
    }

    public Long getUserId() { return userId; }
    public Long getMapId() { return mapId; }
    public void setMapId(Long mapId) { this.mapId = mapId; }
    public int getPosX() { return posX; }
    public void setPosX(int posX) { this.posX = posX; }
    public int getPosY() { return posY; }
    public void setPosY(int posY) { this.posY = posY; }
    public LocalDateTime getLastSeen() { return lastSeen; }
    public void setLastSeen(LocalDateTime lastSeen) { this.lastSeen = lastSeen; }
}