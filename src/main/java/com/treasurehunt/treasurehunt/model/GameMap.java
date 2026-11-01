package com.treasurehunt.treasurehunt.model;

import jakarta.persistence.*;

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

    public GameMap() {}

    public GameMap(String name, String description, String emoji, String color, int width, int height) {
        this.name = name;
        this.description = description;
        this.emoji = emoji;
        this.color = color;
        this.width = width;
        this.height = height;
    }

    public Long getId() { return id; }
    public String getName() { return name; }
    public String getDescription() { return description; }
    public String getEmoji() { return emoji; }
    public String getColor() { return color; }
    public int getWidth() { return width; }
    public int getHeight() { return height; }
}