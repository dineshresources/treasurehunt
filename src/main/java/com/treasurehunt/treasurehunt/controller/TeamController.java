package com.treasurehunt.treasurehunt.controller;

import com.treasurehunt.treasurehunt.service.TeamService;
import org.springframework.web.bind.annotation.*;

import java.security.Principal;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/teams")
public class TeamController {

    public record CodeRequest(String code) {}
    public record TextRequest(String text) {}
    public record MapRequest(Long mapId) {}
    public record SquadRequest(boolean enabled) {}
    public record SquadOfRequest(int squad) {}
    public record DurationRequest(int seconds) {}
    public record WavesRequest(int waves) {}

    private final TeamService teams;

    public TeamController(TeamService teams) {
        this.teams = teams;
    }

    private static Map<String, String> ok(String msg) { return Map.of("message", msg); }

    @GetMapping
    public TeamService.Overview overview(Principal p) { return teams.overview(p.getName()); }

    @PostMapping("/create")
    public Map<String, String> create(Principal p) { teams.create(p.getName()); return ok("Team created"); }

    @PostMapping("/join")
    public Map<String, String> join(@RequestBody CodeRequest req, Principal p) {
        teams.join(p.getName(), req.code());
        return ok("Joined the team");
    }

    @PostMapping("/leave")
    public Map<String, String> leave(Principal p) { teams.leave(p.getName()); return ok("You left the team"); }

    @DeleteMapping("/members/{userId}")
    public Map<String, String> kick(@PathVariable Long userId, Principal p) {
        teams.kick(p.getName(), userId);
        return ok("Player removed");
    }

    @PostMapping("/new-code")
    public Map<String, String> newCode(Principal p) { teams.newCodeForTeam(p.getName()); return ok("New code created"); }

    @PostMapping("/squad")
    public Map<String, String> squad(@RequestBody SquadRequest req, Principal p) {
        teams.setSquadMode(p.getName(), req.enabled());
        return ok("Squad mode updated");
    }

    @PostMapping("/chat")
    public Map<String, String> chat(@RequestBody TextRequest req, Principal p) {
        teams.chat(p.getName(), req.text());
        return ok("Sent");
    }

    @GetMapping("/messages")
    public List<TeamService.MessageView> messages(@RequestParam(defaultValue = "0") long after, Principal p) {
        return teams.messages(p.getName(), after);
    }

    @PostMapping("/start")
    public Map<String, String> start(@RequestBody MapRequest req, Principal p) {
        teams.start(p.getName(), req.mapId());
        return ok("Game started");
    }

    @PostMapping("/shuffle")
    public Map<String, String> shuffle(Principal p) { teams.shuffleSquads(p.getName()); return ok("Squads shuffled"); }

    @PostMapping("/members/{userId}/squad")
    public Map<String, String> memberSquad(@PathVariable Long userId, @RequestBody SquadOfRequest req, Principal p) {
        teams.setMemberSquad(p.getName(), userId, req.squad());
        return ok("Squad changed");
    }

    @PostMapping("/duration")
    public Map<String, String> duration(@RequestBody DurationRequest req, Principal p) {
        teams.setDuration(p.getName(), req.seconds());
        return ok("Time limit updated");
    }

    @PostMapping("/waves")
    public Map<String, String> waves(@RequestBody WavesRequest req, Principal p) {
        teams.setWaves(p.getName(), req.waves());
        return ok("Treasure waves updated");
    }

    @PostMapping("/play")
    public Map<String, String> play(Principal p) { teams.play(p.getName()); return ok("Entering the game"); }

    @PostMapping("/end")
    public Map<String, String> end(Principal p) { teams.endGame(p.getName()); return ok("Game ended"); }

    @GetMapping("/scoreboard")
    public TeamService.Scoreboard scoreboard(Principal p) { return teams.scoreboard(p.getName()); }
}