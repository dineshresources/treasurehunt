package com.treasurehunt.treasurehunt.service;

import com.treasurehunt.treasurehunt.exception.ApiException;
import com.treasurehunt.treasurehunt.model.*;
import com.treasurehunt.treasurehunt.repository.*;
import org.springframework.http.HttpStatus;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.Duration;
import java.time.LocalDateTime;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.locks.ReentrantLock;
import java.util.stream.Collectors;

@Service
public class GameService {

    private static final int ACTIVE_SECONDS = 15;
    private static final int ROUND_SECONDS = 150;      // 2:30

    // ---------- Response objects ----------
    public record MapSummary(Long id, String name, String description, String emoji, String color,
                             long activePlayers, long treasuresLeft, long totalTreasures) {}
    public record TreasureView(Long id, String name, String emoji, int points, int x, int y,
                               boolean collected, String collectedByName, int depth) {}
    public record PlayerView(Long userId, String name, int x, int y, boolean you, boolean boat, int depth) {}
    public record GameState(Long mapId, String name, String emoji, String color, int width, int height,
                            String theme, String tiles, String lowerTiles, int depth, boolean onBoat,
                            List<TreasureView> treasures, List<PlayerView> players,
                            int myScore, int myTreasures, boolean privateGame,
                            long roundSecondsLeft, int roundNo, String lastRound) {}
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

    // ---------- Tile helpers (depth 0 = outside, 1 = underground) ----------
    private char tileAt(GameMap map, int depth, int x, int y) {
        String t = depth == 0 ? map.getTiles() : map.getLowerTiles();
        if (t == null || t.length() < map.getWidth() * map.getHeight()) return '.';
        return t.charAt(y * map.getWidth() + x);
    }

    private List<int[]> cellsOf(String tiles, int width, char ch) {
        List<int[]> out = new ArrayList<>();
        if (tiles == null) return out;
        for (int i = 0; i < tiles.length(); i++) {
            if (tiles.charAt(i) == ch) out.add(new int[]{i % width, i / width});
        }
        return out;
    }

    private int[] spawnPoint(GameMap map) {
        Set<String> occupied = new HashSet<>();
        for (Treasure t : treasures.findByMapId(map.getId())) {
            if (t.getCollectedBy() == null && t.getDepth() == 0) occupied.add(t.getX() + "," + t.getY());
        }
        List<int[]> ok = new ArrayList<>();
        for (int[] c : cellsOf(map.getTiles(), map.getWidth(), 's')) {
            if (!occupied.contains(c[0] + "," + c[1])) ok.add(c);
        }
        if (ok.isEmpty()) return new int[]{random.nextInt(map.getWidth()), random.nextInt(map.getHeight())};
        return ok.get(random.nextInt(ok.size()));
    }

    // Portal pads are paired in reading order: first <-> last, second <-> second-last
    private int[] pairedPad(GameMap map, int x, int y) {
        List<int[]> pads = cellsOf(map.getTiles(), map.getWidth(), 'P');
        for (int i = 0; i < pads.size(); i++) {
            if (pads.get(i)[0] == x && pads.get(i)[1] == y) return pads.get(pads.size() - 1 - i);
        }
        return new int[]{x, y};
    }

    // Cave mouth 'C' (outside) <-> stairs 'S' (underground): i-th in reading order pairs with i-th
    private int[] pairedCell(GameMap map, boolean fromOutside, int x, int y) {
        List<int[]> from = fromOutside ? cellsOf(map.getTiles(), map.getWidth(), 'C')
                                       : cellsOf(map.getLowerTiles(), map.getWidth(), 'S');
        List<int[]> to = fromOutside ? cellsOf(map.getLowerTiles(), map.getWidth(), 'S')
                                     : cellsOf(map.getTiles(), map.getWidth(), 'C');
        for (int i = 0; i < from.size(); i++) {
            if (from.get(i)[0] == x && from.get(i)[1] == y && i < to.size()) return to.get(i);
        }
        return new int[]{x, y};
    }

    // ---------- Home page: list the PUBLIC maps ----------
    public List<MapSummary> listMaps() {
        LocalDateTime since = cutoff();
        return maps.findByTeamIdIsNull().stream().map(m -> new MapSummary(
                m.getId(), m.getName(), m.getDescription(), m.getEmoji(), m.getColor(),
                mapPlayers.countByMapIdAndLastSeenAfter(m.getId(), since),
                treasures.countByMapIdAndCollectedByIsNull(m.getId()),
                treasures.countByMapId(m.getId()))).toList();
    }

    // ---------- The "5th box": busiest public map, random pick if tied or empty ----------
    private Long busiestMapId() {
        LocalDateTime since = cutoff();
        long max = -1;
        List<GameMap> best = new ArrayList<>();
        for (GameMap m : maps.findByTeamIdIsNull()) {
            long c = mapPlayers.countByMapIdAndLastSeenAfter(m.getId(), since);
            if (c > max) { max = c; best.clear(); best.add(m); }
            else if (c == max) best.add(m);
        }
        return best.get(random.nextInt(best.size())).getId();
    }

    // ---------- Start / join a public map (mapId null = busiest map) ----------
    public GameState start(String username, Long mapId) {
        user(username);
        Long target = (mapId != null) ? mapId : busiestMapId();
        GameMap map = maps.findById(target)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Map not found"));
        if (map.getTeamId() != null) {
            throw new ApiException(HttpStatus.FORBIDDEN, "That map is a private team room");
        }
        return enter(username, map);
    }

    // Used by TeamService only, after it has checked that the player belongs to the team
    public GameState startPrivate(String username, Long mapId) {
        GameMap map = maps.findById(mapId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Map not found"));
        return enter(username, map);
    }

    private GameState enter(String username, GameMap map) {
        AppUser u = user(username);
        ensureScore(u.getId());

        int[] spot = spawnPoint(map);
        MapPlayer mp = mapPlayers.findById(u.getId()).orElse(null);
        if (mp == null) {
            mp = new MapPlayer(u.getId(), map.getId(), spot[0], spot[1]);
        } else {
            mp.setMapId(map.getId());
            mp.setPosX(spot[0]);
            mp.setPosY(spot[1]);
        }
        mp.setOnBoat(false);
        mp.setDepth(0);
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
        // only the current treasure wave is shown (older waves are all collected)
        List<Treasure> ts = treasures.findByMapId(map.getId()).stream()
                .filter(t -> t.getWave() == map.getWaveNo()).toList();
        List<MapPlayer> active = mapPlayers.findByMapIdAndLastSeenAfter(map.getId(), cutoff());

        Set<Long> ids = new HashSet<>();
        ts.forEach(t -> { if (t.getCollectedBy() != null) ids.add(t.getCollectedBy()); });
        active.forEach(p -> ids.add(p.getUserId()));
        Map<Long, String> names = users.findAllById(ids).stream()
                .collect(Collectors.toMap(AppUser::getId, AppUser::getInGameName));

        List<TreasureView> tv = ts.stream().map(t -> new TreasureView(
                t.getId(), t.getName(), t.getEmoji(), t.getPoints(), t.getX(), t.getY(),
                t.getCollectedBy() != null,
                t.getCollectedBy() == null ? null : names.get(t.getCollectedBy()),
                t.getDepth())).toList();
        List<PlayerView> pv = active.stream().map(p -> new PlayerView(
                p.getUserId(), names.get(p.getUserId()), p.getPosX(), p.getPosY(),
                p.getUserId().equals(u.getId()), p.isOnBoat(), p.getDepth())).toList();

        PlayerScore score = scores.findById(u.getId()).orElse(new PlayerScore(u.getId()));
        boolean isPublic = map.getTeamId() == null;
        long roundLeft = isPublic && map.getRoundEndsAt() != null
                ? Math.max(0, Duration.between(LocalDateTime.now(), map.getRoundEndsAt()).getSeconds()) : 0;
        return new GameState(map.getId(), map.getName(), map.getEmoji(), map.getColor(),
                map.getWidth(), map.getHeight(), map.getTheme(), map.getTiles(), map.getLowerTiles(),
                me.getDepth(), me.isOnBoat(),
                tv, pv, score.getTotalScore(), score.getTreasuresCollected(),
                !isPublic, roundLeft, map.getRoundNo(), map.getLastRound());
    }

    // ---------- Move (server decides what is walkable) ----------
    public Map<String, Object> move(String username, int x, int y) {
        AppUser u = user(username);
        MapPlayer me = joined(u);
        GameMap map = maps.findById(me.getMapId()).orElseThrow();

        // Jungle river loops: sailing off the top/bottom edge of the river comes out at the other end
        if (me.isOnBoat() && me.getDepth() == 0 && "jungle".equals(map.getTheme())
                && x >= 0 && x < map.getWidth() && (y < 0 || y >= map.getHeight())
                && Math.abs(x - me.getPosX()) + Math.abs(y - me.getPosY()) == 1) {
            int wy = y < 0 ? map.getHeight() - 1 : 0;
            if (tileAt(map, 0, x, wy) == '~') {
                me.setPosX(x);
                me.setPosY(wy);
                me.setLastSeen(LocalDateTime.now());
                mapPlayers.save(me);
                return Map.<String, Object>of("x", x, "y", wy, "onBoat", true,
                        "teleported", false, "depth", 0, "event", "wrap");
            }
        }

        if (x < 0 || y < 0 || x >= map.getWidth() || y >= map.getHeight()) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Position is outside the map");
        }
        if (Math.abs(x - me.getPosX()) + Math.abs(y - me.getPosY()) > 1) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "You can only move one step at a time");
        }

        int depth = me.getDepth();
        char cur = tileAt(map, depth, me.getPosX(), me.getPosY());
        char dst = tileAt(map, depth, x, y);
        switch (dst) {
            case 'T', 'R', '#' -> throw new ApiException(HttpStatus.BAD_REQUEST, "Something is blocking the way");
            case '~' -> {
                if (!me.isOnBoat()) {
                    throw new ApiException(HttpStatus.BAD_REQUEST,
                            "You need a boat to cross water - step onto a dock first");
                }
            }
            case 'F' -> {                                   // waterfall: only one way, straight down
                if (!me.isOnBoat()) {
                    throw new ApiException(HttpStatus.BAD_REQUEST,
                            "You need a boat to cross water - step onto a dock first");
                }
                if (depth != 0 || y != me.getPosY() + 1) {
                    throw new ApiException(HttpStatus.BAD_REQUEST,
                            "The waterfall is too strong - you can only be swept down it, never up");
                }
            }
            case 'B' -> { }          // walkers cross over the bridge, boats sail under it: nothing changes
            case 'D' -> me.setOnBoat(true);                 // docks board the boat
            default -> {                                    // ground, pads, cave mouth, stairs
                if (me.isOnBoat() && cur != 'D') {
                    throw new ApiException(HttpStatus.BAD_REQUEST, "Sail back to a dock to get off the boat");
                }
                me.setOnBoat(false);
            }
        }

        String event = "";
        if (dst == 'P' && depth == 0) {
            int[] to = pairedPad(map, x, y);
            if (to[0] != x || to[1] != y) event = "teleport";
            x = to[0];
            y = to[1];
        } else if (dst == 'C' && depth == 0) {              // walk into a cave
            int[] to = pairedCell(map, true, x, y);
            me.setDepth(1);
            x = to[0];
            y = to[1];
            event = "down";
        } else if (dst == 'S' && depth == 1) {              // climb the stairs
            int[] to = pairedCell(map, false, x, y);
            me.setDepth(0);
            x = to[0];
            y = to[1];
            event = "up";
        } else if (dst == 'F' && depth == 0) {              // swept down the waterfall, still in the boat
            int ly = y;
            while (ly < map.getHeight() && tileAt(map, 0, x, ly) == 'F') ly++;
            int lx = -1;
            if (ly < map.getHeight()) {
                for (int d = 0; d < map.getWidth() && lx < 0; d++) {
                    if (x - d >= 0 && tileAt(map, 0, x - d, ly) == '~') lx = x - d;
                    else if (x + d < map.getWidth() && tileAt(map, 0, x + d, ly) == '~') lx = x + d;
                }
            }
            if (lx < 0) throw new ApiException(HttpStatus.BAD_REQUEST, "The waterfall is too steep to ride down here");
            x = lx;
            y = ly;
            event = "fall";
        }

        me.setPosX(x);
        me.setPosY(y);
        me.setLastSeen(LocalDateTime.now());
        mapPlayers.save(me);
        return Map.<String, Object>of("x", x, "y", y, "onBoat", me.isOnBoat(),
                "teleported", event.equals("teleport"), "depth", me.getDepth(), "event", event);
    }

    // ---------- Round timer for public maps ----------
    @Scheduled(fixedDelay = 2000)
    public void roundTick() {
        try {
            LocalDateTime now = LocalDateTime.now();
            for (GameMap m : maps.findByTeamIdIsNull()) {
                if (m.getRoundEndsAt() == null) {
                    maps.setRoundEnd(m.getId(), now.plusSeconds(ROUND_SECONDS));
                } else if (now.isAfter(m.getRoundEndsAt())) {
                    endRound(m.getId());
                }
            }
        } catch (Exception ignored) { /* try again in 2 seconds */ }
    }

    private static String clean(String s) {
        return s == null ? "?" : s.replaceAll("[\\t\\r\\n]", " ");
    }

    // Round result is stored as lines of: userId <TAB> name <TAB> points
    private void endRound(Long mapId) {
        ReentrantLock lock = mapLocks.computeIfAbsent(mapId, k -> new ReentrantLock());
        lock.lock();
        try {
            tx.executeWithoutResult(status -> {
                Map<Long, Integer> pts = new HashMap<>();
                for (MapPlayer p : mapPlayers.findByMapIdAndLastSeenAfter(mapId, cutoff())) pts.put(p.getUserId(), 0);
                for (Treasure t : treasures.findByMapId(mapId)) {
                    if (t.getCollectedBy() != null) pts.merge(t.getCollectedBy(), t.getPoints(), Integer::sum);
                }
                Map<Long, String> names = users.findAllById(pts.keySet()).stream()
                        .collect(Collectors.toMap(AppUser::getId, AppUser::getInGameName));
                StringBuilder sb = new StringBuilder();
                pts.entrySet().stream()
                        .sorted((a, b) -> b.getValue() - a.getValue())
                        .forEach(e -> sb.append(e.getKey()).append('\t')
                                .append(clean(names.get(e.getKey()))).append('\t')
                                .append(e.getValue()).append('\n'));
                treasures.resetMap(mapId);
                maps.updateRound(mapId, LocalDateTime.now().plusSeconds(ROUND_SECONDS), sb.toString());
            });
        } finally {
            lock.unlock();
        }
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
        if (t.getDepth() != me.getDepth()) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "That treasure is on a different level");
        }
        boolean privateGame = maps.findById(t.getMapId()).map(m -> m.getTeamId() != null).orElse(false);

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
                boolean finished = cleared;
                String note = "";
                if (cleared) {
                    if (!privateGame) {
                        maps.setRoundEnd(t.getMapId(), LocalDateTime.now());   // round ends right away
                        note = " - map cleared, round over!";
                    } else {
                        GameMap gm = maps.findById(t.getMapId()).orElseThrow();
                        if (gm.getWaveNo() < gm.getWaveTotal()) {              // spawn the next wave
                            int next = gm.getWaveNo() + 1;
                            for (Treasure old : treasures.findByMapIdAndWave(t.getMapId(), gm.getWaveNo())) {
                                Treasure n = new Treasure(t.getMapId(), old.getName(), old.getEmoji(),
                                        old.getPoints(), old.getX(), old.getY(), old.getDepth());
                                n.setWave(next);
                                treasures.save(n);
                            }
                            maps.setWave(t.getMapId(), next);
                            note = " - wave " + next + " of " + gm.getWaveTotal() + " begins!";
                            finished = false;
                        } else {
                            note = " - all treasures found!";
                        }
                    }
                }

                int total = scores.findById(u.getId()).map(PlayerScore::getTotalScore).orElse(0);
                String msg = "You collected " + t.getName() + " (+" + t.getPoints() + ")" + note;
                return new CollectResult(true, msg, t.getPoints(), total, finished);
            });
        } finally {
            lock.unlock();
        }
    }
}