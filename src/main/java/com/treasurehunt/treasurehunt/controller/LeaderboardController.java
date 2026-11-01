package com.treasurehunt.treasurehunt.controller;

import com.treasurehunt.treasurehunt.service.LeaderboardService;
import org.springframework.web.bind.annotation.*;

import java.security.Principal;
import java.util.List;

@RestController
@RequestMapping("/api")
public class LeaderboardController {

    private final LeaderboardService leaderboard;

    public LeaderboardController(LeaderboardService leaderboard) {
        this.leaderboard = leaderboard;
    }

    // GET /api/leaderboard?limit=20
    @GetMapping("/leaderboard")
    public List<LeaderboardService.Entry> leaderboard(
            @RequestParam(defaultValue = "20") int limit, Principal p) {
        return leaderboard.top(p.getName(), limit);
    }

    // GET /api/players/{playerId}/score
    @GetMapping("/players/{playerId}/score")
    public LeaderboardService.Entry score(@PathVariable Long playerId, Principal p) {
        return leaderboard.scoreOf(p.getName(), playerId);
    }
}