package com.treasurehunt.treasurehunt.service;

import com.treasurehunt.treasurehunt.exception.ApiException;
import com.treasurehunt.treasurehunt.model.*;
import com.treasurehunt.treasurehunt.repository.*;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.LocalDateTime;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.locks.ReentrantLock;
import java.util.stream.Collectors;

@Service
public class GameService {

    private static final int ACTIVE_SECONDS = 15;

    // ---------- Response objects ----------
    public record MapSummary(Long id, String name, String description, String emoji, String color,
                             long activePlayers, long treasuresLeft, long totalTreasures) {}
    public record TreasureView(Long id, String name, String emoji, int points, int x, int y,
                               boolean collected, String collectedByName) {}
    public record PlayerView(Long userId, String name, int x, int y, boolean you) {}
    public record GameState(Long mapId, String name, String emoji, String color, int width, int height,
                            List<TreasureView> treasures, List<PlayerView> players,
                            int myScore, int myTreasures) {}
    public record CollectResult(boolean success, String message, int pointsAwarded,
                                int totalScore, boolean mapCleared) {}

    private final GameMapRepository maps;
    private final TreasureRepository treasures;
    private final PlayerScoreRepository scores;
    private final MapPlayerRepository mapPlayers;
    private final AppUserRepository users;
    private final TransactionTemplate tx;

    // One lock per map: only one collection per map is processed at a time
    private final ConcurrentHashMap<Long, ReentrantLock> mapLocks = new ConcurrentHashMap<>();
    private final Random random = new Random();

    public GameService(GameMapRepository maps, TreasureRepository treasures, PlayerScoreRepository scores,
                       MapPlayerRepository mapPlayers, AppUserRepository users,
                       PlatformTransactionManager txManager) {
        this.maps = maps;
        this.treasures = treasures;
        this.scores = scores;
        this.mapPlayers = mapPlayers;
        this.users = users;
        this.tx = new TransactionTemplate(txManager);
    }

    private LocalDateTime cutoff() {
        return LocalDateTime.now().minusSeconds(ACTIVE_SECONDS);
    }

    private AppUser user(String username) {
        return users.findByUsername(username)
                .orElseThrow(() -> new ApiException(HttpStatus.UNAUTHORIZED, "Not logged in"));
    }

    private MapPlayer joined(AppUser u) {
        return mapPlayers.findById(u.getId()).orElseThrow(() ->
                new ApiException(HttpStatus.CONFLICT, "You have not joined a map. Call POST /api/game/start first"));
    }

    private synchronized void ensureScore(Long userId) {
        if (!scores.existsById(userId)) scores.save(new PlayerScore(userId));
    }

    // ---------- Home page: list the maps ----------
    public List<MapSummary> listMaps() {
        LocalDateTime since = cutoff();
        return maps.findAll().stream().map(m -> new MapSummary(
                m.getId(), m.getName(), m.getDescription(), m.getEmoji(), m.getColor(),
                mapPlayers.countByMapIdAndLastSeenAfter(m.getId(), since),
                treasures.countByMapIdAndCollectedByIsNull(m.getId()),
                treasures.countByMapId(m.getId()))).toList();
    }

    // ---------- The "5th box": busiest map, random pick if tied or empty ----------
    private Long busiestMapId() {
        LocalDateTime since = cutoff();
        long max = -1;
        List<GameMap> best = new ArrayList<>();
        for (GameMap m : maps.findAll()) {
            long c = mapPlayers.countByMapIdAndLastSeenAfter(m.getId(), since);
            if (c > max) { max = c; best.clear(); best.add(m); }
            else if (c == max) best.add(m);
        }
        return best.get(random.nextInt(best.size())).getId();
    }

    // ---------- Start / join a map (mapId null = busiest map) ----------
    public GameState start(String username, Long mapId) {
        AppUser u = user(username);
        Long target = (mapId != null) ? mapId : busiestMapId();
        GameMap map = maps.findById(target)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Map not found"));
        ensureScore(u.getId());

        int x = random.nextInt(map.getWidth());
        int y = random.nextInt(map.getHeight());
        MapPlayer mp = mapPlayers.findById(u.getId()).orElse(null);
        if (mp == null) {
            mp = new MapPlayer(u.getId(), map.getId(), x, y);
        } else {
            mp.setMapId(map.getId());
            mp.setPosX(x);
            mp.setPosY(y);
        }
        mp.setLastSeen(LocalDateTime.now());
        mapPlayers.save(mp);
        return state(username);
    }

    public void leave(String username) {
        AppUser u = user(username);
        if (mapPlayers.existsById(u.getId())) mapPlayers.deleteById(u.getId());
    }

    // ---------- Current map state (also works as a heartbeat) ----------
    public GameState state(String username) {
        AppUser u = user(username);
        MapPlayer me = joined(u);
        me.setLastSeen(LocalDateTime.now());
        mapPlayers.save(me);

        GameMap map = maps.findById(me.getMapId()).orElseThrow();
        List<Treasure> ts = treasures.findByMapId(map.getId());
        List<MapPlayer> active = mapPlayers.findByMapIdAndLastSeenAfter(map.getId(), cutoff());

        Set<Long> ids = new HashSet<>();
        ts.forEach(t -> { if (t.getCollectedBy() != null) ids.add(t.getCollectedBy()); });
        active.forEach(p -> ids.add(p.getUserId()));
        Map<Long, String> names = users.findAllById(ids).stream()
                .collect(Collectors.toMap(AppUser::getId, AppUser::getInGameName));

        List<TreasureView> tv = ts.stream().map(t -> new TreasureView(
                t.getId(), t.getName(), t.getEmoji(), t.getPoints(), t.getX(), t.getY(),
                t.getCollectedBy() != null,
                t.getCollectedBy() == null ? null : names.get(t.getCollectedBy()))).toList();
        List<PlayerView> pv = active.stream().map(p -> new PlayerView(
                p.getUserId(), names.get(p.getUserId()), p.getPosX(), p.getPosY(),
                p.getUserId().equals(u.getId()))).toList();

        PlayerScore score = scores.findById(u.getId()).orElse(new PlayerScore(u.getId()));
        return new GameState(map.getId(), map.getName(), map.getEmoji(), map.getColor(),
                map.getWidth(), map.getHeight(), tv, pv,
                score.getTotalScore(), score.getTreasuresCollected());
    }

    // ---------- Move ----------
    public Map<String, Integer> move(String username, int x, int y) {
        AppUser u = user(username);
        MapPlayer me = joined(u);
        GameMap map = maps.findById(me.getMapId()).orElseThrow();
        if (x < 0 || y < 0 || x >= map.getWidth() || y >= map.getHeight()) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Position is outside the map");
        }
                if (x < 0 || y < 0 || x >= map.getWidth() || y >= map.getHeight()) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Position is outside the map");
        }
        // NEW: only one step at a time
        if (Math.abs(x - me.getPosX()) + Math.abs(y - me.getPosY()) > 1) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "You can only move one step at a time");
        }
        me.setPosX(x);
        me.setPosY(y);
        me.setLastSeen(LocalDateTime.now());
        mapPlayers.save(me);
        return Map.of("x", x, "y", y);
    }

    // ---------- Collect a treasure (thread-safe) ----------
    public CollectResult collect(String username, Long treasureId) {
        AppUser u = user(username);
        MapPlayer me = joined(u);
        Treasure t = treasures.findById(treasureId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Treasure not found"));
        if (!t.getMapId().equals(me.getMapId())) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "That treasure is not on your map");
        }

        // Layer 1: Java lock, one collection at a time per map.
        // The transaction runs INSIDE the lock, so it is committed before the next player enters.
        ReentrantLock lock = mapLocks.computeIfAbsent(t.getMapId(), k -> new ReentrantLock());
        lock.lock();
        try {
            return tx.execute(status -> {
                // Layer 2: atomic conditional UPDATE in MySQL (only one row can ever match)
                int claimed = treasures.claim(treasureId, u.getId(), LocalDateTime.now());
                if (claimed == 0) {
                    throw new ApiException(HttpStatus.CONFLICT, "Treasure already collected by another player");
                }
                scores.addPoints(u.getId(), t.getPoints());

                boolean cleared = treasures.countByMapIdAndCollectedByIsNull(t.getMapId()) == 0;
                if (cleared) treasures.resetMap(t.getMapId());

                int total = scores.findById(u.getId()).map(PlayerScore::getTotalScore).orElse(0);
                String msg = "You collected " + t.getName() + " (+" + t.getPoints() + ")"
                        + (cleared ? " - map cleared, treasures respawned!" : "");
                return new CollectResult(true, msg, t.getPoints(), total, cleared);
            });
        } finally {
            lock.unlock();
        }
    }
}