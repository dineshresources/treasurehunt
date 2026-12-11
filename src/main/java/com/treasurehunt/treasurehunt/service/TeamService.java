package com.treasurehunt.treasurehunt.service;

import com.treasurehunt.treasurehunt.exception.ApiException;
import com.treasurehunt.treasurehunt.model.*;
import com.treasurehunt.treasurehunt.repository.*;
import org.springframework.http.HttpStatus;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

import java.security.SecureRandom;
import java.time.Duration;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.*;
import java.util.function.Supplier;
import java.util.stream.Collectors;

@Service
public class TeamService {

    public static final int MAX_MEMBERS = 6;
    public static final int DEFAULT_SECONDS = 150;      // 2:30
    public static final int MIN_SECONDS = 120;          // 2 min  (squad battle only)
    public static final int MAX_SECONDS = 900;          // 15 min (squad battle only)
    private static final int CODE_LENGTH = 8;
    private static final String ALPHABET = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789";   // no 0/O/1/I confusion
    private static final Duration CODE_TTL = Duration.ofHours(2);
    private static final String LOBBY = "LOBBY", PLAYING = "PLAYING";

    // ---------- Response objects ----------
    public record MemberView(Long userId, String inGameName, String username, boolean leader,
                             boolean you, int squad, boolean inGame) {}
    public record TeamView(Long id, String code, long codeSecondsLeft, boolean youAreLeader, String status,
                           boolean squadMode, boolean canSquad, String gameMapName, String lastResult,
                           int maxMembers, int durationSeconds, long gameSecondsLeft,
                           int redCount, int blueCount, int waves, String resultData,
                           List<MemberView> members) {}
    public record Overview(TeamView team) {}
    public record MessageView(Long id, String name, String text, String time, boolean you) {}
    public record ScoreRow(Long userId, String name, int points, int treasures, int squad) {}
    public record Scoreboard(boolean active, boolean over, boolean squadMode, int redPoints, int bluePoints,
                             int treasuresLeft, long secondsLeft, int waveNo, int waveTotal,
                             List<ScoreRow> rows) {}

    private final TeamRepository teams;
    private final TeamMemberRepository members;
    private final TeamMessageRepository messages;
    private final AppUserRepository users;
    private final GameMapRepository maps;
    private final TreasureRepository treasures;
    private final MapPlayerRepository mapPlayers;
    private final GameService game;
    private final TransactionTemplate tx;

    // create / join / leave / start all run one at a time, so the 6-player limit can never be beaten
    private final Object lock = new Object();
    private final SecureRandom random = new SecureRandom();

    public TeamService(TeamRepository teams, TeamMemberRepository members, TeamMessageRepository messages,
                       AppUserRepository users, GameMapRepository maps, TreasureRepository treasures,
                       MapPlayerRepository mapPlayers, GameService game,
                       PlatformTransactionManager txManager) {
        this.teams = teams;
        this.members = members;
        this.messages = messages;
        this.users = users;
        this.maps = maps;
        this.treasures = treasures;
        this.mapPlayers = mapPlayers;
        this.game = game;
        this.tx = new TransactionTemplate(txManager);
    }

    // ---------- helpers ----------
    private <T> T locked(Supplier<T> work) {
        synchronized (lock) {
            return tx.execute(s -> work.get());
        }
    }

    private void lockedRun(Runnable work) {
        locked(() -> { work.run(); return null; });
    }

    private AppUser user(String username) {
        return users.findByUsername(username)
                .orElseThrow(() -> new ApiException(HttpStatus.UNAUTHORIZED, "Not logged in"));
    }

    private TeamMember membership(AppUser u) {
        return members.findByUserId(u.getId())
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "You are not in a team"));
    }

    private Team teamOf(TeamMember m) {
        return teams.findById(m.getTeamId())
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Team not found"));
    }

    private Team leaderTeam(AppUser u) {
        Team t = teamOf(membership(u));
        if (!t.getLeaderId().equals(u.getId())) {
            throw new ApiException(HttpStatus.FORBIDDEN, "Only the team leader can do that");
        }
        return t;
    }

    private Team lobbyLeaderTeam(AppUser u) {
        Team t = leaderTeam(u);
        if (PLAYING.equals(t.getStatus())) {
            throw new ApiException(HttpStatus.CONFLICT, "You cannot change this during a game");
        }
        return t;
    }

    private String newCode() {
        while (true) {
            StringBuilder sb = new StringBuilder();
            for (int i = 0; i < CODE_LENGTH; i++) sb.append(ALPHABET.charAt(random.nextInt(ALPHABET.length())));
            String code = sb.toString();
            if (!teams.existsByCode(code)) return code;
        }
    }

    private void dropGame(Long mapId) {
        mapPlayers.deleteAllByMap(mapId);
        treasures.deleteAllByMap(mapId);
        maps.deleteById(mapId);
    }

    private void disband(Team t) {
        if (t.getGameMapId() != null) dropGame(t.getGameMapId());
        messages.deleteAllByTeam(t.getId());
        members.deleteAllByTeam(t.getId());
        teams.deleteById(t.getId());
    }

    private void removeMember(Team t, Long userId) {
        members.findByUserId(userId).ifPresent(members::delete);
        if (t.getGameMapId() != null) {
            mapPlayers.findById(userId).ifPresent(mp -> {
                if (mp.getMapId().equals(t.getGameMapId())) mapPlayers.delete(mp);
            });
        }
        List<TeamMember> left = members.findByTeamIdOrderByIdAsc(t.getId());
        if (left.isEmpty()) {
            disband(t);
        } else if (t.getLeaderId().equals(userId)) {
            t.setLeaderId(left.get(0).getUserId());        // leadership passes to the longest-standing member
            teams.save(t);
        }
    }

    /** Splits everyone evenly into Red (1) and Blue (2). */
    private void assignSquads(Team t, boolean shuffle) {
        List<TeamMember> list = new ArrayList<>(members.findByTeamIdOrderByIdAsc(t.getId()));
        if (shuffle) Collections.shuffle(list, random);
        for (int i = 0; i < list.size(); i++) {
            list.get(i).setSquad(i % 2 == 0 ? 1 : 2);
            members.save(list.get(i));
        }
    }

    private void clearSquads(Team t) {
        for (TeamMember m : members.findByTeamIdOrderByIdAsc(t.getId())) {
            m.setSquad(0);
            members.save(m);
        }
    }

    // ---------- create / join / leave ----------
    public void create(String username) {
        lockedRun(() -> {
            AppUser u = user(username);
            if (members.findByUserId(u.getId()).isPresent()) {
                throw new ApiException(HttpStatus.CONFLICT, "You are already in a team. Leave it first");
            }
            Team t = new Team();
            t.setCode(newCode());
            t.setLeaderId(u.getId());
            t.setCodeExpiresAt(LocalDateTime.now().plus(CODE_TTL));
            Team saved = teams.save(t);
            members.save(new TeamMember(saved.getId(), u.getId()));
        });
    }

    public void join(String username, String rawCode) {
        lockedRun(() -> {
            AppUser u = user(username);
            String code = rawCode == null ? "" : rawCode.replaceAll("\\s", "").toUpperCase();
            if (code.length() != CODE_LENGTH) {
                throw new ApiException(HttpStatus.BAD_REQUEST, "A team code has " + CODE_LENGTH + " characters");
            }
            Team t = teams.findByCode(code)
                    .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "No team with that code"));
            Optional<TeamMember> existing = members.findByUserId(u.getId());
            if (existing.isPresent()) {
                throw new ApiException(HttpStatus.CONFLICT, existing.get().getTeamId().equals(t.getId())
                        ? "You are already in this team" : "Leave your current team first");
            }
            if (LocalDateTime.now().isAfter(t.getCodeExpiresAt())) {
                throw new ApiException(HttpStatus.GONE, "This code has expired - ask the leader for a new one");
            }
            if (PLAYING.equals(t.getStatus())) {
                throw new ApiException(HttpStatus.CONFLICT, "That team is in a game right now");
            }
            List<TeamMember> current = members.findByTeamIdOrderByIdAsc(t.getId());
            if (current.size() >= MAX_MEMBERS) {
                throw new ApiException(HttpStatus.CONFLICT, "That team is full (max " + MAX_MEMBERS + " players)");
            }
            TeamMember nm = new TeamMember(t.getId(), u.getId());
            if (t.isSquadMode()) {                           // new player joins the smaller squad
                long red = current.stream().filter(m -> m.getSquad() == 1).count();
                long blue = current.stream().filter(m -> m.getSquad() == 2).count();
                nm.setSquad(red <= blue ? 1 : 2);
            }
            members.save(nm);
        });
    }

    public void leave(String username) {
        lockedRun(() -> {
            AppUser u = user(username);
            Team t = teamOf(membership(u));
            removeMember(t, u.getId());
        });
    }

    public void kick(String username, Long targetUserId) {
        lockedRun(() -> {
            AppUser u = user(username);
            Team t = leaderTeam(u);
            if (targetUserId.equals(u.getId())) {
                throw new ApiException(HttpStatus.BAD_REQUEST, "Use Leave team to leave");
            }
            TeamMember target = members.findByUserId(targetUserId)
                    .filter(m -> m.getTeamId().equals(t.getId()))
                    .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "That player is not in your team"));
            removeMember(t, target.getUserId());
        });
    }

    public void newCodeForTeam(String username) {
        lockedRun(() -> {
            Team t = leaderTeam(user(username));
            t.setCode(newCode());
            t.setCodeExpiresAt(LocalDateTime.now().plus(CODE_TTL));
            teams.save(t);
        });
    }

    // ---------- squad battle settings ----------
    public void setSquadMode(String username, boolean enabled) {
        lockedRun(() -> {
            Team t = lobbyLeaderTeam(user(username));
            if (enabled) {
                int n = (int) members.countByTeamId(t.getId());
                if (n < 2 || n % 2 != 0) {
                    throw new ApiException(HttpStatus.BAD_REQUEST,
                            "Squad battle needs an even number of players (2, 4 or 6)");
                }
                t.setSquadMode(true);
                assignSquads(t, true);
            } else {
                t.setSquadMode(false);
                t.setDurationSeconds(DEFAULT_SECONDS);       // normal team games are always 2:30
                clearSquads(t);
            }
            teams.save(t);
        });
    }

    public void shuffleSquads(String username) {
        lockedRun(() -> {
            Team t = lobbyLeaderTeam(user(username));
            if (!t.isSquadMode()) throw new ApiException(HttpStatus.BAD_REQUEST, "Turn on Squad battle first");
            assignSquads(t, true);
        });
    }

    public void setMemberSquad(String username, Long targetUserId, int squad) {
        lockedRun(() -> {
            Team t = lobbyLeaderTeam(user(username));
            if (!t.isSquadMode()) throw new ApiException(HttpStatus.BAD_REQUEST, "Turn on Squad battle first");
            if (squad != 1 && squad != 2) throw new ApiException(HttpStatus.BAD_REQUEST, "Squad must be 1 (Red) or 2 (Blue)");
            TeamMember m = members.findByUserId(targetUserId)
                    .filter(x -> x.getTeamId().equals(t.getId()))
                    .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "That player is not in your team"));
            m.setSquad(squad);
            members.save(m);
        });
    }

    public void setDuration(String username, int seconds) {
        lockedRun(() -> {
            Team t = lobbyLeaderTeam(user(username));
            if (!t.isSquadMode()) {
                throw new ApiException(HttpStatus.BAD_REQUEST, "Only squad battles can change the time limit");
            }
            if (seconds < MIN_SECONDS || seconds > MAX_SECONDS) {
                throw new ApiException(HttpStatus.BAD_REQUEST, "Time limit must be between 2 and 15 minutes");
            }
            t.setDurationSeconds(seconds);
            teams.save(t);
        });
    }

    /** How many times the treasures spawn in a team game (1 = once, up to 5). */
    public void setWaves(String username, int waves) {
        lockedRun(() -> {
            Team t = lobbyLeaderTeam(user(username));
            if (waves < 1 || waves > 5) {
                throw new ApiException(HttpStatus.BAD_REQUEST, "Treasure waves must be between 1 and 5");
            }
            t.setWaves(waves);
            teams.save(t);
        });
    }

    // ---------- chat (lobby only) ----------
    @Transactional
    public void chat(String username, String text) {
        AppUser u = user(username);
        Team t = teamOf(membership(u));
        if (PLAYING.equals(t.getStatus())) {
            throw new ApiException(HttpStatus.CONFLICT, "Chat is turned off while a game is running");
        }
        String s = text == null ? "" : text.trim();
        if (s.isEmpty()) throw new ApiException(HttpStatus.BAD_REQUEST, "Type a message first");
        if (s.length() > 300) throw new ApiException(HttpStatus.BAD_REQUEST, "Message too long (max 300 characters)");
        messages.save(new TeamMessage(t.getId(), u.getId(), s));
    }

    @Transactional(readOnly = true)
    public List<MessageView> messages(String username, long after) {
        AppUser u = user(username);
        Team t = teamOf(membership(u));
        List<TeamMessage> list = messages.findTop100ByTeamIdAndIdGreaterThanOrderByIdAsc(t.getId(), after);
        Map<Long, String> names = users.findAllById(
                list.stream().map(TeamMessage::getUserId).collect(Collectors.toSet()))
                .stream().collect(Collectors.toMap(AppUser::getId, AppUser::getInGameName));
        DateTimeFormatter fmt = DateTimeFormatter.ofPattern("HH:mm");
        return list.stream().map(m -> new MessageView(m.getId(),
                names.getOrDefault(m.getUserId(), "?"), m.getBody(),
                m.getCreatedAt().format(fmt), m.getUserId().equals(u.getId()))).toList();
    }

    // ---------- the private game ----------
    public void start(String username, Long mapId) {
        lockedRun(() -> {
            AppUser u = user(username);
            Team t = leaderTeam(u);
            if (PLAYING.equals(t.getStatus())) {
                throw new ApiException(HttpStatus.CONFLICT, "A game is already running");
            }
            if (mapId == null) throw new ApiException(HttpStatus.BAD_REQUEST, "Pick a map first");
            GameMap src = maps.findById(mapId)
                    .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Map not found"));
            if (src.getTeamId() != null) {
                throw new ApiException(HttpStatus.BAD_REQUEST, "Pick one of the four public maps");
            }
            List<TeamMember> list = members.findByTeamIdOrderByIdAsc(t.getId());
            if (t.isSquadMode()) {
                long red = list.stream().filter(m -> m.getSquad() == 1).count();
                long blue = list.stream().filter(m -> m.getSquad() == 2).count();
                if (list.size() < 2 || list.size() % 2 != 0 || red != blue) {
                    throw new ApiException(HttpStatus.BAD_REQUEST,
                            "Red and Blue need the same number of players (" + red + " vs " + blue + ")");
                }
            } else {
                t.setDurationSeconds(DEFAULT_SECONDS);
            }

            // a private copy of the map, with every treasure back in place
            GameMap copy = new GameMap(src.getName() + " (Team " + t.getId() + ")", src.getDescription(),
                    src.getEmoji(), src.getColor(), src.getWidth(), src.getHeight(),
                    src.getTheme(), src.getTiles(), src.getLowerTiles());
            copy.setTeamId(t.getId());
            copy.setWaveTotal(t.getWaves());
            GameMap saved = maps.save(copy);
            for (Treasure tr : treasures.findByMapId(src.getId())) {
                treasures.save(new Treasure(saved.getId(), tr.getName(), tr.getEmoji(), tr.getPoints(),
                        tr.getX(), tr.getY(), tr.getDepth()));
            }

            t.setStatus(PLAYING);
            t.setGameMapId(saved.getId());
            t.setLastResult(null);
            t.setLastResultData(null);
            t.setEndsAt(LocalDateTime.now().plusSeconds(t.getDurationSeconds()));
            teams.save(t);
        });
    }

    /** A member enters the team's private map. */
    public void play(String username) {
        AppUser u = user(username);
        Team t = teamOf(membership(u));
        if (!PLAYING.equals(t.getStatus()) || t.getGameMapId() == null) {
            throw new ApiException(HttpStatus.CONFLICT, "No game is running");
        }
        game.startPrivate(username, t.getGameMapId());
    }

    public void endGame(String username) {
        lockedRun(() -> {
            Team t = leaderTeam(user(username));
            if (!PLAYING.equals(t.getStatus()) || t.getGameMapId() == null) {
                throw new ApiException(HttpStatus.CONFLICT, "No game is running");
            }
            finishGame(t, "");
        });
    }

    /** Saves the result, returns the team to the lobby and deletes the private map. */
    private void finishGame(Team t, String prefix) {
        Long mapId = t.getGameMapId();
        Scoreboard b = buildScoreboard(t);
        t.setLastResult(prefix + summary(b));
        t.setLastResultData(rowsData(b));
        t.setStatus(LOBBY);
        t.setGameMapId(null);
        t.setEndsAt(null);
        teams.save(t);
        dropGame(mapId);
    }

    /** Every 2 seconds: end games whose time is up, or whose treasures are all found. */
    @Scheduled(fixedDelay = 2000)
    public void endExpiredGames() {
        try {
            LocalDateTime now = LocalDateTime.now();
            for (Team t : teams.findByStatus(PLAYING)) {
                Long mapId = t.getGameMapId();
                boolean timeUp = t.getEndsAt() != null && now.isAfter(t.getEndsAt());
                boolean allFound = mapId != null && treasures.countByMapId(mapId) > 0
                        && treasures.countByMapIdAndCollectedByIsNull(mapId) == 0;
                if (!timeUp && !allFound) continue;
                String prefix = allFound ? "All treasures found! " : "Time is up! ";
                Long id = t.getId();
                lockedRun(() -> teams.findById(id)
                        .filter(x -> PLAYING.equals(x.getStatus()) && x.getGameMapId() != null)
                        .ifPresent(x -> finishGame(x, prefix)));
            }
        } catch (Exception ignored) { /* try again in 2 seconds */ }
    }

    private Scoreboard buildScoreboard(Team t) {
        List<TeamMember> list = members.findByTeamIdOrderByIdAsc(t.getId());
        List<Treasure> ts = treasures.findByMapId(t.getGameMapId());   // all waves: points add up
        Map<Long, int[]> got = new HashMap<>();          // userId -> {points, count}
        int left = 0;
        for (Treasure tr : ts) {
            if (tr.getCollectedBy() == null) { left++; continue; }
            int[] a = got.computeIfAbsent(tr.getCollectedBy(), k -> new int[2]);
            a[0] += tr.getPoints();
            a[1]++;
        }
        Map<Long, String> names = users.findAllById(
                list.stream().map(TeamMember::getUserId).collect(Collectors.toSet()))
                .stream().collect(Collectors.toMap(AppUser::getId, AppUser::getInGameName));

        List<ScoreRow> rows = new ArrayList<>();
        int red = 0, blue = 0;
        for (TeamMember m : list) {
            int[] a = got.getOrDefault(m.getUserId(), new int[2]);
            int squad = t.isSquadMode() ? m.getSquad() : 0;
            rows.add(new ScoreRow(m.getUserId(), names.getOrDefault(m.getUserId(), "?"), a[0], a[1], squad));
            if (squad == 1) red += a[0];
            if (squad == 2) blue += a[0];
        }
        rows.sort(Comparator.comparingInt(ScoreRow::points).reversed());
        long secs = t.getEndsAt() == null ? 0
                : Math.max(0, Duration.between(LocalDateTime.now(), t.getEndsAt()).getSeconds());
        GameMap gm = maps.findById(t.getGameMapId()).orElse(null);
        int waveNo = gm == null ? 1 : gm.getWaveNo();
        int waveTotal = gm == null ? 1 : gm.getWaveTotal();
        return new Scoreboard(true, left == 0 && !ts.isEmpty(), t.isSquadMode(), red, blue, left, secs,
                waveNo, waveTotal, rows);
    }

    private static String clean(String s) {
        return s == null ? "?" : s.replaceAll("[\\t\\r\\n]", " ");
    }

    // result lines: userId <TAB> name <TAB> points <TAB> squad
    private String rowsData(Scoreboard b) {
        StringBuilder sb = new StringBuilder();
        for (ScoreRow r : b.rows()) {
            sb.append(r.userId()).append('\t').append(clean(r.name())).append('\t')
              .append(r.points()).append('\t').append(r.squad()).append('\n');
        }
        return sb.toString();
    }

    private String summary(Scoreboard b) {
        StringBuilder sb = new StringBuilder();
        if (b.squadMode()) {
            sb.append("Red ").append(b.redPoints()).append(" vs Blue ").append(b.bluePoints()).append(" - ")
              .append(b.redPoints() > b.bluePoints() ? "Red squad wins"
                      : b.bluePoints() > b.redPoints() ? "Blue squad wins" : "it's a draw").append(". ");
        }
        sb.append("Players: ").append(b.rows().stream()
                .map(r -> r.name() + " " + r.points()).collect(Collectors.joining(", ")));
        return sb.toString();
    }

    @Transactional(readOnly = true)
    public Scoreboard scoreboard(String username) {
        Team t = teamOf(membership(user(username)));
        if (!PLAYING.equals(t.getStatus()) || t.getGameMapId() == null) {
            return new Scoreboard(false, false, false, 0, 0, 0, 0, 1, 1, List.of());
        }
        return buildScoreboard(t);
    }

    // ---------- everything the Teams page needs ----------
    @Transactional(readOnly = true)
    public Overview overview(String username) {
        AppUser me = user(username);
        Optional<TeamMember> mine = members.findByUserId(me.getId());
        if (mine.isEmpty()) return new Overview(null);
        Team t = teams.findById(mine.get().getTeamId()).orElse(null);
        if (t == null) return new Overview(null);

        List<TeamMember> list = members.findByTeamIdOrderByIdAsc(t.getId());
        Map<Long, AppUser> people = users.findAllById(
                list.stream().map(TeamMember::getUserId).collect(Collectors.toSet()))
                .stream().collect(Collectors.toMap(AppUser::getId, u -> u));
        boolean playing = PLAYING.equals(t.getStatus()) && t.getGameMapId() != null;
        LocalDateTime cutoff = LocalDateTime.now().minusSeconds(15);

        List<MemberView> mv = new ArrayList<>();
        int red = 0, blue = 0;
        for (TeamMember m : list) {
            AppUser u = people.get(m.getUserId());
            if (u == null) continue;
            boolean inGame = playing && mapPlayers.findById(u.getId())
                    .map(mp -> mp.getMapId().equals(t.getGameMapId()) && mp.getLastSeen().isAfter(cutoff))
                    .orElse(false);
            int squad = t.isSquadMode() ? m.getSquad() : 0;
            if (squad == 1) red++;
            if (squad == 2) blue++;
            mv.add(new MemberView(u.getId(), u.getInGameName(), u.getUsername(),
                    u.getId().equals(t.getLeaderId()), u.getId().equals(me.getId()), squad, inGame));
        }
        String mapName = playing
                ? maps.findById(t.getGameMapId()).map(g -> g.getName().replaceAll("\\s*\\(Team \\d+\\)$", "")).orElse(null)
                : null;
        long secs = Math.max(0, Duration.between(LocalDateTime.now(), t.getCodeExpiresAt()).getSeconds());
        long gameSecs = playing && t.getEndsAt() != null
                ? Math.max(0, Duration.between(LocalDateTime.now(), t.getEndsAt()).getSeconds()) : 0;
        boolean canSquad = list.size() >= 2 && list.size() % 2 == 0;

        return new Overview(new TeamView(t.getId(), t.getCode(), secs,
                t.getLeaderId().equals(me.getId()), t.getStatus(), t.isSquadMode(), canSquad,
                mapName, t.getLastResult(), MAX_MEMBERS,
                t.isSquadMode() ? t.getDurationSeconds() : DEFAULT_SECONDS, gameSecs, red, blue,
                t.getWaves(), t.getLastResultData(), mv));
    }
}