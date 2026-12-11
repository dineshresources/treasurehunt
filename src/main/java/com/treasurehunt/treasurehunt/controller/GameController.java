package com.treasurehunt.treasurehunt.controller;

import com.treasurehunt.treasurehunt.service.GameService;
import org.springframework.web.bind.annotation.*;

import java.security.Principal;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/game")
public class GameController {

    public record StartRequest(Long mapId) {}
    public record MoveRequest(int x, int y) {}

    private final GameService game;

    public GameController(GameService game) {
        this.game = game;
    }

    @GetMapping("/maps")
    public List<GameService.MapSummary> maps() {
        return game.listMaps();
    }

    // body {"mapId": 2} joins that map; empty body {} joins the busiest map
    @PostMapping("/start")
    public GameService.GameState start(@RequestBody(required = false) StartRequest req, Principal p) {
        return game.start(p.getName(), req == null ? null : req.mapId());
    }

    @GetMapping("/map")
    public GameService.GameState map(Principal p) {
        return game.state(p.getName());
    }

        @PostMapping("/move")
    public Map<String, Object> move(@RequestBody MoveRequest req, Principal p) {
        return game.move(p.getName(), req.x(), req.y());
    }

    @PostMapping("/collect/{treasureId}")
    public GameService.CollectResult collect(@PathVariable Long treasureId, Principal p) {
        return game.collect(p.getName(), treasureId);
    }

    @PostMapping("/leave")
    public Map<String, String> leave(Principal p) {
        game.leave(p.getName());
        return Map.of("message", "Left the map");
    }
}