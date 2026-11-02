package com.treasurehunt.treasurehunt.model;

import jakarta.persistence.*;
import java.time.LocalDateTime;

@Entity
@Table(name = "game_maps")
public class GameMap {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, unique = true, length = 50)
    private String name;

    @Column(nullable = false, length = 200)
    private String description;

    @Column(nullable = false, length = 10)
    private String emoji;

    @Column(nullable = false, length = 20)
    private String color;

    @Column(nullable = false)
    private int width;

    @Column(nullable = false)
    private int height;

    // pirate / jungle / frozen / desert (controls how the client draws the map)
    @Column(length = 20)
    private String theme;

    // width*height characters, row by row:
    // . s = ground (s = main area, used for spawning)   T = tree/cactus   R = rock
    // ~ = water   D = dock   B = bridge   P = portal pad
    @Column(columnDefinition = "TEXT")
    private String tiles;

    // underground level: '#' = wall, '.' = floor, 'S' = stairs up
    @Column(columnDefinition = "TEXT")
    private String lowerTiles;

    // set only on the private copies made for team games (null = normal public map)
    private Long teamId;
    public Long getTeamId() { return teamId; }
    public void setTeamId(Long teamId) { this.teamId = teamId; }

    // round timer for public maps
    private LocalDateTime roundEndsAt;

    @Column(nullable = false, columnDefinition = "int default 0")
    private int roundNo = 0;

    @Column(columnDefinition = "TEXT")
    private String lastRound;

    // team games: treasure waves (public maps always have 1)
    @Column(nullable = false, columnDefinition = "int default 1")
    private int waveNo = 100;

    @Column(nullable = false, columnDefinition = "int default 1")
    private int waveTotal = 1;

    public LocalDateTime getRoundEndsAt() { return roundEndsAt; }
    public int getRoundNo() { return roundNo; }
    public String getLastRound() { return lastRound; }
    
    public int getWaveNo() { return waveNo; }
    public int getWaveTotal() { return waveTotal; }
    public void setWaveTotal(int waveTotal) { this.waveTotal = waveTotal; }

    public GameMap() {}

    public GameMap(String name, String description, String emoji, String color, int width, int height) {
        this.name = name;
        this.description = description;
        this.emoji = emoji;
        this.color = color;
        this.width = width;
        this.height = height;
    }

    public GameMap(String name, String description, String emoji, String color,
                   int width, int height, String theme, String tiles) {
        this(name, description, emoji, color, width, height);
        this.theme = theme;
        this.tiles = tiles;
    }

    public GameMap(String name, String description, String emoji, String color,
                   int width, int height, String theme, String tiles, String lowerTiles) {
        this(name, description, emoji, color, width, height, theme, tiles);
        this.lowerTiles = lowerTiles;
    }

    public Long getId() { return id; }
    public String getName() { return name; }
    public String getDescription() { return description; }
    public String getEmoji() { return emoji; }
    public String getColor() { return color; }
    public int getWidth() { return width; }
    public int getHeight() { return height; }
    public String getTheme() { return theme; }
    public String getTiles() { return tiles; }
    public String getLowerTiles() { return lowerTiles; }
}