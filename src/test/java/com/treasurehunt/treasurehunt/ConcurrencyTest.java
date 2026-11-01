package com.treasurehunt.treasurehunt;

import com.treasurehunt.treasurehunt.exception.ApiException;
import com.treasurehunt.treasurehunt.model.*;
import com.treasurehunt.treasurehunt.repository.*;
import com.treasurehunt.treasurehunt.service.GameService;
import com.treasurehunt.treasurehunt.service.LeaderboardService;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpStatus;

import java.util.*;
import java.util.concurrent.*;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest
class ConcurrencyTest {

    private static final int PLAYERS = 20;

    @Autowired GameService game;
    @Autowired LeaderboardService leaderboard;
    @Autowired GameMapRepository maps;
    @Autowired TreasureRepository treasures;
    @Autowired AppUserRepository users;
    @Autowired PlayerScoreRepository scores;
    @Autowired MapPlayerRepository mapPlayers;

    GameMap map;
    List<AppUser> players = new ArrayList<>();
    Treasure sentinel;   // never collected, so the map never "clears" and respawns during a test

    @BeforeEach
    void setUp() {
        String tag = String.valueOf(System.nanoTime());
        map = maps.save(new GameMap("Test Arena " + tag, "test", "T", "#000000", 12, 8));
        sentinel = treasures.save(new Treasure(map.getId(), "Sentinel", "S", 1, 0, 0));
        for (int i = 0; i < PLAYERS; i++) {
            AppUser u = users.save(new AppUser("ctest_" + i + "_" + tag, "not-a-real-hash", "Tester" + i));
            players.add(u);
            game.start(u.getUsername(), map.getId());
        }
    }

    @AfterEach
    void cleanUp() {
        treasures.deleteAll(treasures.findByMapId(map.getId()));
        for (AppUser u : players) {
            mapPlayers.deleteById(u.getId());
            scores.deleteById(u.getId());
            users.deleteById(u.getId());
        }
        maps.deleteById(map.getId());
    }

    /** Result of one collect attempt. */
    record Attempt(int playerIndex, Long treasureId, boolean success, int points, HttpStatus failure) {}

    private Attempt tryCollect(int idx, Long treasureId) {
        try {
            GameService.CollectResult r = game.collect(players.get(idx).getUsername(), treasureId);
            return new Attempt(idx, treasureId, true, r.pointsAwarded(), null);
        } catch (ApiException e) {
            return new Attempt(idx, treasureId, false, 0, e.getStatus());
        }
    }

    /** Runs all tasks at the same instant (released together by a latch). */
    private List<Attempt> fireTogether(List<Callable<List<Attempt>>> tasks) throws Exception {
        ExecutorService pool = Executors.newFixedThreadPool(tasks.size());
        CountDownLatch ready = new CountDownLatch(tasks.size());
        CountDownLatch go = new CountDownLatch(1);
        List<Future<List<Attempt>>> futures = new ArrayList<>();
        for (Callable<List<Attempt>> t : tasks) {
            futures.add(pool.submit(() -> {
                ready.countDown();
                go.await();
                return t.call();
            }));
        }
        ready.await();
        go.countDown();
        List<Attempt> all = new ArrayList<>();
        for (Future<List<Attempt>> f : futures) all.addAll(f.get(60, TimeUnit.SECONDS));
        pool.shutdown();
        return all;
    }

    // ---------------------------------------------------------------
    // Test 1: 20 players grab the SAME treasure at the same moment
    // ---------------------------------------------------------------
    @Test
    void sameTreasure_isCollectedByExactlyOnePlayer() throws Exception {
        Treasure target = treasures.save(new Treasure(map.getId(), "Golden Crown", "C", 50, 5, 5));

        List<Callable<List<Attempt>>> tasks = new ArrayList<>();
        for (int i = 0; i < PLAYERS; i++) {
            final int idx = i;
            tasks.add(() -> List.of(tryCollect(idx, target.getId())));
        }
        List<Attempt> results = fireTogether(tasks);

        List<Attempt> winners = results.stream().filter(Attempt::success).toList();
        List<Attempt> losers = results.stream().filter(a -> !a.success()).toList();

        assertEquals(1, winners.size(), "exactly one player must win the treasure");
        assertEquals(PLAYERS - 1, losers.size());
        assertTrue(losers.stream().allMatch(a -> a.failure() == HttpStatus.CONFLICT),
                "every loser must get 409 Conflict");

        Long winnerId = players.get(winners.get(0).playerIndex()).getId();
        assertEquals(winnerId, treasures.findById(target.getId()).orElseThrow().getCollectedBy(),
                "database must record the winner");

        int dbTotal = players.stream()
                .mapToInt(u -> scores.findById(u.getId()).map(PlayerScore::getTotalScore).orElse(0)).sum();
        assertEquals(50, dbTotal, "only one player may have received the 50 points");
        assertEquals(50, scores.findById(winnerId).orElseThrow().getTotalScore());

        System.out.println("[TEST 1] 20 players raced for one treasure -> 1 winner, 19 rejected (409). Score total = " + dbTotal);
    }

    // ---------------------------------------------------------------
    // Test 2: 20 players race for 10 treasures, scores must stay consistent
    // ---------------------------------------------------------------
    @Test
    void manyPlayersManyTreasures_eachTreasureOnce_scoresConsistent() throws Exception {
        List<Treasure> prizes = new ArrayList<>();
        for (int i = 1; i <= 10; i++) {
            prizes.add(treasures.save(new Treasure(map.getId(), "Prize" + i, "P", i * 10, i, i % 8)));
        }
        int expectedTotal = prizes.stream().mapToInt(Treasure::getPoints).sum();   // 550

        List<Callable<List<Attempt>>> tasks = new ArrayList<>();
        for (int i = 0; i < PLAYERS; i++) {
            final int idx = i;
            tasks.add(() -> {
                List<Treasure> order = new ArrayList<>(prizes);
                Collections.shuffle(order);                    // each player tries in a different order
                List<Attempt> mine = new ArrayList<>();
                for (Treasure t : order) mine.add(tryCollect(idx, t.getId()));
                return mine;
            });
        }
        List<Attempt> results = fireTogether(tasks);
        List<Attempt> wins = results.stream().filter(Attempt::success).toList();

        // each treasure won exactly once
        Map<Long, Long> winsPerTreasure = wins.stream()
                .collect(Collectors.groupingBy(Attempt::treasureId, Collectors.counting()));
        assertEquals(10, winsPerTreasure.size(), "all 10 treasures must be collected");
        assertTrue(winsPerTreasure.values().stream().allMatch(c -> c == 1), "no treasure collected twice");

        // all other attempts were clean 409 rejections
        assertTrue(results.stream().filter(a -> !a.success()).allMatch(a -> a.failure() == HttpStatus.CONFLICT));

        // database owners match the winners
        for (Attempt w : wins) {
            assertEquals(players.get(w.playerIndex()).getId(),
                    treasures.findById(w.treasureId()).orElseThrow().getCollectedBy());
        }

        // memory (what the API returned) == database (what MySQL stored), per player
        int dbSum = 0;
        for (int i = 0; i < PLAYERS; i++) {
            final int idx = i;
            int expectedPoints = wins.stream().filter(a -> a.playerIndex() == idx).mapToInt(Attempt::points).sum();
            long expectedCount = wins.stream().filter(a -> a.playerIndex() == idx).count();
            PlayerScore s = scores.findById(players.get(i).getId()).orElseThrow();
            assertEquals(expectedPoints, s.getTotalScore(), "score mismatch for player " + i);
            assertEquals(expectedCount, s.getTreasuresCollected(), "treasure count mismatch for player " + i);
            dbSum += s.getTotalScore();
        }
        assertEquals(expectedTotal, dbSum, "no points lost or duplicated");

        // leaderboard is sorted correctly after all those collections
        List<LeaderboardService.Entry> board = leaderboard.top(players.get(0).getUsername(), 10000);
        Set<Long> ours = players.stream().map(AppUser::getId).collect(Collectors.toSet());
        List<LeaderboardService.Entry> mine = board.stream().filter(e -> ours.contains(e.userId())).toList();
        for (int i = 1; i < mine.size(); i++) {
            assertTrue(mine.get(i - 1).totalScore() >= mine.get(i).totalScore(),
                    "leaderboard must be sorted by score, highest first");
        }

        System.out.println("[TEST 2] 20 players x 10 treasures -> 10 wins, " + (results.size() - wins.size())
                + " rejected. DB total = " + dbSum + " (expected " + expectedTotal + "). Leaderboard sorted correctly.");
    }
}