package com.treasurehunt.treasurehunt.config;

import java.util.*;

public final class MapGenerator {

    public static final int SIZE = 20;

    public static final int CAVES = 2;

    public record Result(String tiles, List<int[]> treasureCells) {}

    private MapGenerator() {}

    public static Result generate(String theme, int treasureCount, long seed) {
        Random r = new Random(seed);
        char[][] g = new char[SIZE][SIZE];            // g[y][x]
        for (char[] row : g) Arrays.fill(row, '.');

        // ---------- 1. base terrain ----------
        switch (theme) {
            case "pirate" -> {
                for (char[] row : g) Arrays.fill(row, '~');
                blob(g, 4, 10, 5, 9, '.', r);          // mainland
                blob(g, 14, 4, 3.2, 2.6, '.', r);      // islands
                blob(g, 15, 12, 3.5, 3, '.', r);
                blob(g, 11, 17, 2.5, 1.8, '.', r);
            }
            case "jungle" -> {
                for (int y = 0; y < SIZE; y++) {       // winding 2-wide river with 2 bridges
                    int cx = 9 + (int) Math.round(3 * Math.sin(y / 3.0));
                    char c = (y == 5 || y == 14) ? 'B' : (y == 16 || y == 17) ? 'F' : '~';                    g[y][cx - 1] = c;
                    g[y][cx] = c;
                }
            }
            case "desert" -> blob(g, 14, 6, 2.6, 2.2, '~', r);   // oasis
            default -> { }
        }

        // tiny specks of land can never get a dock: turn them into water
        List<List<int[]>> specks = components(g);
        for (int i = 1; i < specks.size(); i++) {
            if (specks.get(i).size() < 3) for (int[] c : specks.get(i)) g[c[1]][c[0]] = '~';
        }

        // ---------- 2. docks: one per island, two per big region ----------
        for (List<int[]> comp : components(g)) {
            if (comp.size() < 3) continue;
            List<int[]> shore = new ArrayList<>();
            for (int[] c : comp) if (g[c[1]][c[0]] == '.' && touches(g, c[0], c[1], '~')) shore.add(c);
            Collections.shuffle(shore, r);
            int docks = comp.size() >= 30 ? 2 : 1;
            for (int i = 0; i < Math.min(docks, shore.size()); i++) g[shore.get(i)[1]][shore.get(i)[0]] = 'D';
        }

        // ---------- 3. obstacles (never allowed to cut the land in two) ----------
        int[][] regionSize = new int[SIZE][SIZE];
        for (List<int[]> comp : components(g)) for (int[] c : comp) regionSize[c[1]][c[0]] = comp.size();
        double[] pr = switch (theme) {
            case "jungle" -> new double[]{0.15, 0.03};
            case "frozen" -> new double[]{0.12, 0.06};
            case "desert" -> new double[]{0.06, 0.04};
            default -> new double[]{0.07, 0.02};
        };
        for (int y = 0; y < SIZE; y++) {
            for (int x = 0; x < SIZE; x++) {
                if (g[y][x] != '.' || regionSize[y][x] < 30 || near(g, x, y, "DB")) continue;
                double p = r.nextDouble();
                if (p < pr[0]) placeSafely(g, x, y, 'T');
                else if (p < pr[0] + pr[1]) placeSafely(g, x, y, 'R');
            }
        }
        if (!theme.equals("pirate")) {                 // wall of trees around the map edge
            for (int i = 0; i < SIZE; i++) {
                if (g[0][i] == '.') placeSafely(g, i, 0, 'T');
                if (g[SIZE - 1][i] == '.') placeSafely(g, i, SIZE - 1, 'T');
                if (g[i][0] == '.') placeSafely(g, 0, i, 'T');
                if (g[i][SIZE - 1] == '.') placeSafely(g, SIZE - 1, i, 'T');
            }
        }

        // ---------- 4. mark the main walkable area 's' (spawn + treasure area) ----------
        List<List<int[]>> comps = components(g);
        for (int[] c : comps.get(0)) if (g[c[1]][c[0]] == '.') g[c[1]][c[0]] = 's';

        // ---------- 5. portal pads (frozen): one in each quarter of the map ----------
        if (theme.equals("frozen")) {
            int[][] quarters = {{0, 0}, {10, 0}, {0, 10}, {10, 10}};
            for (int[] q : quarters) {
                List<int[]> cells = new ArrayList<>();
                for (int y = q[1]; y < q[1] + 10; y++)
                    for (int x = q[0]; x < q[0] + 10; x++)
                        if (g[y][x] == 's') cells.add(new int[]{x, y});
                if (!cells.isEmpty()) {
                    int[] c = cells.get(r.nextInt(cells.size()));
                    g[c[1]][c[0]] = 'P';
                }
            }
        }

        // ---------- 5b. cave entrances on the main walkable area ----------
        List<int[]> groundCells = new ArrayList<>();
        for (int y = 0; y < SIZE; y++) for (int x = 0; x < SIZE; x++) if (g[y][x] == 's') groundCells.add(new int[]{x, y});
        Collections.shuffle(groundCells, r);
        for (int i = 0; i < Math.min(CAVES, groundCells.size()); i++) {
            g[groundCells.get(i)[1]][groundCells.get(i)[0]] = 'C';
        }

        // ---------- 6. treasure cells: pirate puts up to 3 on islands ----------
        List<int[]> out = new ArrayList<>();
        if (theme.equals("pirate")) {
            for (int i = 1; i < comps.size() && out.size() < 3 && out.size() < treasureCount; i++) {
                if (comps.get(i).size() < 3) continue;
                List<int[]> cs = new ArrayList<>();
                for (int[] c : comps.get(i)) if (g[c[1]][c[0]] == '.') cs.add(c);
                if (!cs.isEmpty()) out.add(cs.get(r.nextInt(cs.size())));
            }
        }
        List<int[]> main = new ArrayList<>();
        for (int y = 0; y < SIZE; y++) for (int x = 0; x < SIZE; x++) if (g[y][x] == 's') main.add(new int[]{x, y});
        Collections.shuffle(main, r);
        for (int i = 0; out.size() < treasureCount && i < main.size(); i++) out.add(main.get(i));

        StringBuilder sb = new StringBuilder();
        for (char[] row : g) sb.append(row);
        return new Result(sb.toString(), out);
    }

    // ---------- helpers ----------
    private static boolean isLand(char c) { return c == '.' || c == 's' || c == 'B' || c == 'D'; }

    private static void blob(char[][] g, double cx, double cy, double rx, double ry, char ch, Random r) {
        for (int y = 0; y < SIZE; y++) {
            for (int x = 0; x < SIZE; x++) {
                double dx = (x - cx) / rx, dy = (y - cy) / ry;
                if (dx * dx + dy * dy <= 1 + (r.nextDouble() - 0.5) * 0.3) g[y][x] = ch;
            }
        }
    }

    private static boolean touches(char[][] g, int x, int y, char ch) {
        int[][] d = {{1, 0}, {-1, 0}, {0, 1}, {0, -1}};
        for (int[] v : d) {
            int nx = x + v[0], ny = y + v[1];
            if (nx >= 0 && ny >= 0 && nx < SIZE && ny < SIZE && g[ny][nx] == ch) return true;
        }
        return false;
    }

    private static boolean near(char[][] g, int x, int y, String chars) {
        for (int dy = -1; dy <= 1; dy++)
            for (int dx = -1; dx <= 1; dx++) {
                int nx = x + dx, ny = y + dy;
                if (nx >= 0 && ny >= 0 && nx < SIZE && ny < SIZE && chars.indexOf(g[ny][nx]) >= 0) return true;
            }
        return false;
    }

    /** Puts an obstacle on (x,y) only if its walkable neighbours stay connected to each other. */
    private static boolean placeSafely(char[][] g, int x, int y, char obstacle) {
        char old = g[y][x];
        g[y][x] = obstacle;
        int[][] d = {{1, 0}, {-1, 0}, {0, 1}, {0, -1}};
        List<int[]> nb = new ArrayList<>();
        for (int[] v : d) {
            int nx = x + v[0], ny = y + v[1];
            if (nx >= 0 && ny >= 0 && nx < SIZE && ny < SIZE && isLand(g[ny][nx])) nb.add(new int[]{nx, ny});
        }
        boolean ok = true;
        if (nb.size() > 1) {
            boolean[][] seen = new boolean[SIZE][SIZE];
            ArrayDeque<int[]> q = new ArrayDeque<>();
            q.add(nb.get(0));
            seen[nb.get(0)[1]][nb.get(0)[0]] = true;
            while (!q.isEmpty()) {
                int[] c = q.poll();
                for (int[] v : d) {
                    int nx = c[0] + v[0], ny = c[1] + v[1];
                    if (nx >= 0 && ny >= 0 && nx < SIZE && ny < SIZE && !seen[ny][nx] && isLand(g[ny][nx])) {
                        seen[ny][nx] = true;
                        q.add(new int[]{nx, ny});
                    }
                }
            }
            for (int[] n : nb) if (!seen[n[1]][n[0]]) ok = false;
        }
        if (!ok) g[y][x] = old;
        return ok;
    }

    /** Connected land areas, biggest first. */
    private static List<List<int[]>> components(char[][] g) {
        boolean[][] seen = new boolean[SIZE][SIZE];
        List<List<int[]>> out = new ArrayList<>();
        int[][] d = {{1, 0}, {-1, 0}, {0, 1}, {0, -1}};
        for (int y = 0; y < SIZE; y++) {
            for (int x = 0; x < SIZE; x++) {
                if (seen[y][x] || !isLand(g[y][x])) continue;
                List<int[]> comp = new ArrayList<>();
                ArrayDeque<int[]> q = new ArrayDeque<>();
                q.add(new int[]{x, y});
                seen[y][x] = true;
                while (!q.isEmpty()) {
                    int[] c = q.poll();
                    comp.add(c);
                    for (int[] v : d) {
                        int nx = c[0] + v[0], ny = c[1] + v[1];
                        if (nx >= 0 && ny >= 0 && nx < SIZE && ny < SIZE && !seen[ny][nx] && isLand(g[ny][nx])) {
                            seen[ny][nx] = true;
                            q.add(new int[]{nx, ny});
                        }
                    }
                }
                out.add(comp);
            }
        }
        out.sort((a, b) -> b.size() - a.size());
        return out;
    }
}