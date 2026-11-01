package com.treasurehunt.treasurehunt.controller;

import com.treasurehunt.treasurehunt.service.FriendService;
import org.springframework.web.bind.annotation.*;

import java.security.Principal;
import java.util.Map;

@RestController
@RequestMapping("/api/friends")
public class FriendController {

    public record RequestBodyDto(String username) {}

    private final FriendService friends;

    public FriendController(FriendService friends) {
        this.friends = friends;
    }

    @GetMapping
    public FriendService.Overview overview(Principal p) {
        return friends.overview(p.getName());
    }

    @PostMapping("/request")
    public Map<String, String> send(@RequestBody RequestBodyDto req, Principal p) {
        friends.sendRequest(p.getName(), req.username());
        return Map.of("message", "Request sent");
    }

    @PostMapping("/{id}/accept")
    public Map<String, String> accept(@PathVariable Long id, Principal p) {
        friends.accept(p.getName(), id);
        return Map.of("message", "Friend added");
    }

    @PostMapping("/{id}/decline")
    public Map<String, String> decline(@PathVariable Long id, Principal p) {
        friends.declineOrCancel(p.getName(), id);
        return Map.of("message", "Request removed");
    }

    @DeleteMapping("/{id}")
    public Map<String, String> remove(@PathVariable Long id, Principal p) {
        friends.remove(p.getName(), id);
        return Map.of("message", "Friend removed");
    }
}