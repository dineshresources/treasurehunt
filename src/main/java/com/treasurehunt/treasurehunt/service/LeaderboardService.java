package com.treasurehunt.treasurehunt.service;

import com.treasurehunt.treasurehunt.exception.ApiException;
import com.treasurehunt.treasurehunt.model.AppUser;
import com.treasurehunt.treasurehunt.model.PlayerScore;
import com.treasurehunt.treasurehunt.repository.AppUserRepository;
import com.treasurehunt.treasurehunt.repository.PlayerScoreRepository;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

@Service
public class LeaderboardService {

    public record Entry(int rank, Long userId, String inGameName, String username,
                        int totalScore, int treasuresCollected, boolean you) {}

    private final PlayerScoreRepository scores;
    private final AppUserRepository users;

    public LeaderboardService(PlayerScoreRepository scores, AppUserRepository users) {
        this.scores = scores;
        this.users = users;
    }

    // Full ranked list (rank 1 = best). Reads straight from MySQL.
    private List<Entry> ranked(Long currentUserId) {
        List<PlayerScore> all = scores.findAllByOrderByTotalScoreDescTreasuresCollectedDescUserIdAsc();
        Map<Long, AppUser> byId = users.findAllById(
                all.stream().map(PlayerScore::getUserId).toList())
                .stream().collect(Collectors.toMap(AppUser::getId, u -> u));

        List<Entry> out = new ArrayList<>();
        int rank = 1;
        for (PlayerScore s : all) {
            AppUser u = byId.get(s.getUserId());
            if (u == null) continue;
            out.add(new Entry(rank++, u.getId(), u.getInGameName(), u.getUsername(),
                    s.getTotalScore(), s.getTreasuresCollected(),
                    u.getId().equals(currentUserId)));
        }
        return out;
    }

    public List<Entry> top(String username, int limit) {
        Long me = users.findByUsername(username).map(AppUser::getId).orElse(-1L);
        List<Entry> all = ranked(me);
        return all.subList(0, Math.min(Math.max(limit, 1), all.size()));
    }

    public Entry scoreOf(String viewer, Long playerId) {
        Long me = users.findByUsername(viewer).map(AppUser::getId).orElse(-1L);
        AppUser target = users.findById(playerId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Player not found"));
        return ranked(me).stream()
                .filter(e -> e.userId().equals(playerId))
                .findFirst()
                // player exists but has never joined a game yet
                .orElse(new Entry(0, target.getId(), target.getInGameName(), target.getUsername(),
                        0, 0, target.getId().equals(me)));
    }
}