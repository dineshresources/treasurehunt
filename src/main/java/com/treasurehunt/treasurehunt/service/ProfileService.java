package com.treasurehunt.treasurehunt.service;

import com.treasurehunt.treasurehunt.exception.ApiException;
import com.treasurehunt.treasurehunt.model.AppUser;
import com.treasurehunt.treasurehunt.model.PlayerScore;
import com.treasurehunt.treasurehunt.repository.AppUserRepository;
import com.treasurehunt.treasurehunt.repository.PlayerScoreRepository;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.LinkedHashMap;
import java.util.Map;

@Service
public class ProfileService {

    private final AppUserRepository users;
    private final PlayerScoreRepository scores;
    private final PasswordEncoder encoder;

    public ProfileService(AppUserRepository users, PlayerScoreRepository scores, PasswordEncoder encoder) {
        this.users = users;
        this.scores = scores;
        this.encoder = encoder;
    }

    private AppUser user(String username) {
        return users.findByUsername(username)
                .orElseThrow(() -> new ApiException(HttpStatus.UNAUTHORIZED, "Not logged in"));
    }

    private void checkPassword(AppUser u, String currentPassword) {
        if (currentPassword == null || !encoder.matches(currentPassword, u.getPasswordHash())) {
            throw new ApiException(HttpStatus.FORBIDDEN, "Current password is incorrect");
        }
    }

    @Transactional(readOnly = true)
    public Map<String, Object> get(String username) {
        AppUser u = user(username);
        PlayerScore s = scores.findById(u.getId()).orElse(new PlayerScore(u.getId()));
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("id", u.getId());
        m.put("username", u.getUsername());
        m.put("inGameName", u.getInGameName());
        m.put("createdAt", u.getCreatedAt().toString());
        m.put("totalScore", s.getTotalScore());
        m.put("treasuresCollected", s.getTreasuresCollected());
        return m;
    }

    @Transactional
    public void changeInGameName(String username, String newName) {
        AppUser u = user(username);
        String n = newName == null ? "" : newName.trim();
        if (n.length() < 2 || n.length() > 30) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "In-game name must be 2-30 characters");
        }
        u.setInGameName(n);
        users.save(u);
    }

    /** Returns the new username. */
    @Transactional
    public String changeUsername(String username, String newUsername, String currentPassword) {
        AppUser u = user(username);
        checkPassword(u, currentPassword);
        String n = newUsername == null ? "" : newUsername.trim();
        if (!n.matches("^[A-Za-z0-9_]{3,30}$")) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Username must be 3-30 letters, digits or underscores");
        }
        if (n.equals(u.getUsername())) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "That is already your username");
        }
        if (users.existsByUsername(n)) {
            throw new ApiException(HttpStatus.CONFLICT, "Username already taken");
        }
        u.setUsername(n);
        users.save(u);
        return n;
    }

    @Transactional
    public void changePassword(String username, String currentPassword, String newPassword) {
        AppUser u = user(username);
        checkPassword(u, currentPassword);
        if (newPassword == null || newPassword.length() < 6 || newPassword.length() > 100) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Password must be 6-100 characters");
        }
        u.setPasswordHash(encoder.encode(newPassword));
        users.save(u);
    }
}