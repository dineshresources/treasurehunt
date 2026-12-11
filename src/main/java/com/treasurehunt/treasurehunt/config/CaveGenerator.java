package com.treasurehunt.treasurehunt.config;

import java.util.*;

public final class CaveGenerator {

    public record Result(String tiles, List<int[]> treasureCells) {}

    private CaveGenerator() {}

    /** forcedFloor = cells where waterfalls land, they must be walkable and connected. */
    public static Result generate(int stairs, int treasureCount, List<int[]> forcedFloor, long seed) {
        final int S = MapGenerator.SIZE;
        Random r = new Random(seed);
        char[][] g = new char[S][S];
        for (char[] row : g) Arrays.fill(row, '#');

        int[][] centers = {{5, 5}, {14, 5}, {5, 14}, {14, 14}, {10, 10}};
        for (int[] c : centers) {
            double rx = 3.4 + r.nextDouble(), ry = 3.0 + r.nextDouble();
            for (int y = 0; y < S; y++)
                for (int x = 0; x < S; x++) {
                    double dx = (x - c[0]) / rx, dy = (y - c[1]) / ry;
                    if (dx * dx + dy * dy <= 1 + (r.nextDouble() - 0.5) * 0.3) g[y][x] = '.';
                }
            g[c[1]][c[0]] = '.';
            carveLine(g, c[0], c[1], 10, 10);
        }
        for (int i = 0; i < S; i++) {                      // solid outer wall
            g[0][i] = '#'; g[S - 1][i] = '#'; g[i][0] = '#'; g[i][S - 1] = '#';
        }
        Set<String> forced = new HashSet<>();
        for (int[] f : forcedFloor) {
            g[f[1]][f[0]] = '.';
            carveLine(g, f[0], f[1], 10, 10);
            forced.add(f[0] + "," + f[1]);
        }

        List<int[]> floor = new ArrayList<>();
        for (int y = 1; y < S - 1; y++)
            for (int x = 1; x < S - 1; x++)
                if (g[y][x] == '.' && !forced.contains(x + "," + y)) floor.add(new int[]{x, y});
        Collections.shuffle(floor, r);

        int idx = 0;
        for (int i = 0; i < stairs && idx < floor.size(); i++, idx++) {
            g[floor.get(idx)[1]][floor.get(idx)[0]] = 'S';
        }
        List<int[]> treasure = new ArrayList<>();
        for (int i = 0; i < treasureCount && idx < floor.size(); i++, idx++) treasure.add(floor.get(idx));

        StringBuilder sb = new StringBuilder();
        for (char[] row : g) sb.append(row);
        return new Result(sb.toString(), treasure);
    }

    // 2-wide L-shaped corridor
    private static void carveLine(char[][] g, int x1, int y1, int x2, int y2) {
        int x = x1;
        while (x != x2) { g[y1][x] = '.'; g[y1 + 1][x] = '.'; x += Integer.compare(x2, x); }
        int y = y1;
        while (y != y2) { g[y][x2] = '.'; g[y][x2 + 1] = '.'; y += Integer.compare(y2, y); }
        g[y2][x2] = '.';
    }
}