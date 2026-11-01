package com.treasurehunt.treasurehunt.controller;

import com.treasurehunt.treasurehunt.service.ProfileService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.web.context.HttpSessionSecurityContextRepository;
import org.springframework.security.web.context.SecurityContextRepository;
import org.springframework.web.bind.annotation.*;

import java.security.Principal;
import java.util.Map;

@RestController
@RequestMapping("/api/profile")
public class ProfileController {

    public record NameRequest(String inGameName) {}
    public record UsernameRequest(String newUsername, String currentPassword) {}
    public record PasswordRequest(String currentPassword, String newPassword) {}

    private final ProfileService profile;
    private final SecurityContextRepository contextRepo = new HttpSessionSecurityContextRepository();

    public ProfileController(ProfileService profile) {
        this.profile = profile;
    }

    @GetMapping
    public Map<String, Object> get(Principal p) {
        return profile.get(p.getName());
    }

    @PutMapping("/ingame-name")
    public Map<String, String> name(@RequestBody NameRequest req, Principal p) {
        profile.changeInGameName(p.getName(), req.inGameName());
        return Map.of("message", "In-game name updated");
    }

    @PutMapping("/username")
    public Map<String, String> username(@RequestBody UsernameRequest req, Principal p,
                                        HttpServletRequest request, HttpServletResponse response) {
        String newName = profile.changeUsername(p.getName(), req.newUsername(), req.currentPassword());

        // The session still says "old username": swap in the new one so the user stays logged in
        Authentication old = SecurityContextHolder.getContext().getAuthentication();
        Authentication fresh = UsernamePasswordAuthenticationToken.authenticated(
                newName, null, old.getAuthorities());
        SecurityContext ctx = SecurityContextHolder.createEmptyContext();
        ctx.setAuthentication(fresh);
        SecurityContextHolder.setContext(ctx);
        contextRepo.saveContext(ctx, request, response);

        return Map.of("message", "Username updated", "username", newName);
    }

    @PutMapping("/password")
    public Map<String, String> password(@RequestBody PasswordRequest req, Principal p) {
        profile.changePassword(p.getName(), req.currentPassword(), req.newPassword());
        return Map.of("message", "Password updated");
    }
}