package data.scripts.betterautopilot;

import com.fs.starfarer.api.impl.campaign.terrain.HyperspaceTerrainPlugin;
import com.fs.starfarer.api.util.Misc;
import org.lwjgl.util.vector.Vector2f;

import java.util.PriorityQueue;

/**
 * Long hyperspace legs: a way around deep hyperspace (0.1.52). Storms happen only in deep hyperspace (the game's cloud
 * tiles), and the storm slow-down holds the fleet at the go-slow speed for most of the way through it. The cloud tiles
 * are known for the whole map, storm cells only near the fleet, so the route is planned on the clouds: a coarse grid of
 * the share of cloud tiles, a search for the quickest way over it (cloud counts as slower), and the first corner of that
 * way as the point to fly to. Taken when it saves time and stays within the storm detour limit.
 */
final class BAClouds {
    /** Tiles per coarse cell side (the game's tile is 200 units). */
    static final int FACTOR = 5;
    /** Share of the way through deep hyperspace that is flown at the go-slow speed (storm slow-down). */
    static final float STORM_SHARE = 0.7f;
    /** Legs shorter than this are left to the storm detour and slow-down. */
    static final float MIN_LEG = 8000f;
    /** Time the route must save to be taken, and to be kept once taken. */
    static final float SAVING = 0.08f, SAVING_KEEP = 0.02f;
    /** A corner is kept until reached unless a new route is this much quicker. */
    static final float KEEP = 1.05f;
    static final float CHECK_EVERY = 3f, GRID_EVERY = 300f;
    static final int MAX_NODES = 40000;
    /** The furthest a route is planned ahead: it bounds the search (about 5,000 cells) and the time one search takes. */
    static final float HORIZON = 60000f;

    private float[][] grid;
    private float x0, y0, cs;
    private Object gridFor;
    private float gridAge;
    private Object key;
    private float[] wp;
    private float wpRest, checkIn;
    /** Of the route last taken: extra length in units, and the share of the time saved. */
    float extra, saved;

    void reset() { wp = null; key = null; checkIn = 0f; }

    /** Drops the cloud map (a new game was loaded). */
    void forget() { reset(); grid = null; gridFor = null; }

    /**
     * The point to fly to on the way from P to B around deep hyperspace, or null for the straight line. slowTimes: how
     * many times longer the go-slow speed takes than the travel speed. maxExtra: the most extra length, as a share of the leg.
     */
    float[] waypoint(HyperspaceTerrainPlugin h, Object target, float px, float py, float bx, float by, float slowTimes,
                     float maxExtra, float dt) {
        if (target != key) { key = target; wp = null; checkIn = 0f; }
        gridAge += dt;
        checkIn -= dt;
        if (BAGeom.dist(px, py, bx, by) < MIN_LEG) { wp = null; return null; }
        if (grid == null || gridFor != h || gridAge > GRID_EVERY) build(h);
        if (grid == null) return null;
        boolean reached = wp != null && BAGeom.dist(px, py, wp[0], wp[1]) < cs * 0.75f;
        if (checkIn > 0f && !reached) return wp;
        checkIn = CHECK_EVERY;
        float k = 1f + (Math.max(1f, slowTimes) - 1f) * STORM_SHARE;
        float[] r = route(grid, x0, y0, cs, px, py, bx, by, k, maxExtra, wp == null ? SAVING : SAVING_KEEP);
        if (r == null) { wp = null; return null; }
        if (wp != null && !reached && lineCost(grid, x0, y0, cs, px, py, wp[0], wp[1], k) + wpRest <= r[2] * KEEP) return wp;
        wp = new float[] {r[0], r[1]};
        wpRest = r[3];
        extra = r[4] - BAGeom.dist(px, py, bx, by);
        saved = r[5] <= 0f ? 0f : 1f - r[2] / r[5];
        return wp;
    }

    /** The coarse cloud map: for each cell of FACTOR x FACTOR tiles, the share that is deep hyperspace. */
    private void build(HyperspaceTerrainPlugin h) {
        grid = null;
        gridFor = h;
        gridAge = 0f;
        int[][] tiles = h.getTiles();
        if (tiles == null || tiles.length == 0 || tiles[0] == null || tiles[0].length == 0 || Misc.getHyperspaceTerrain() == null) return;
        int w = tiles.length, hh = tiles[0].length;
        float size = h.getTileSize();
        if (size <= 0f) return;
        Vector2f centre = Misc.getHyperspaceTerrain().getLocation();
        x0 = centre.x - w * size / 2f;
        y0 = centre.y - hh * size / 2f;
        cs = size * FACTOR;
        int cw = (w + FACTOR - 1) / FACTOR, ch = (hh + FACTOR - 1) / FACTOR;
        float[][] g = new float[cw][ch];
        int[][] n = new int[cw][ch];
        for (int i = 0; i < w; i++) {
            int[] col = tiles[i];
            if (col == null) continue;
            int ci = i / FACTOR;
            for (int j = 0; j < hh && j < col.length; j++) {
                n[ci][j / FACTOR]++;
                if (col[j] >= 0) g[ci][j / FACTOR] += 1f;
            }
        }
        for (int i = 0; i < cw; i++) for (int j = 0; j < ch; j++) g[i][j] = n[i][j] == 0 ? 0f : g[i][j] / n[i][j];
        grid = g;
    }

    // ---------------- pure ----------------

    static float frac(float[][] g, float x0, float y0, float cs, float x, float y) {
        int i = (int) Math.floor((x - x0) / cs), j = (int) Math.floor((y - y0) / cs);
        if (i < 0 || j < 0 || i >= g.length || j >= g[i].length) return 0f;
        return g[i][j];
    }

    /** Length of A-B with the part in cloud counted k times (by each cell's cloud share). */
    static float lineCost(float[][] g, float x0, float y0, float cs, float ax, float ay, float bx, float by, float k) {
        float len = BAGeom.dist(ax, ay, bx, by);
        if (len <= 0f) return 0f;
        int n = Math.max(1, (int) Math.ceil(len / (cs * 0.5f)));
        float cost = 0f, part = len / n;
        for (int s = 0; s < n; s++) {
            float f = (s + 0.5f) / n;
            cost += part * (1f + (k - 1f) * frac(g, x0, y0, cs, ax + (bx - ax) * f, ay + (by - ay) * f));
        }
        return cost;
    }

    /**
     * {x, y, cost, cost from that point on, length, cost of the straight line} of the quickest way from P to B over the cloud map: x, y is its first
     * corner. Null when the straight line is as good (saves less than `saving`), or when no way within maxExtra more
     * length saves that much.
     */
    static float[] route(float[][] g, float x0, float y0, float cs, float px, float py, float bx, float by, float k,
                         float maxExtra, float saving) {
        // a very long leg is planned as far as HORIZON along the line; the rest is planned as the fleet gets there
        float whole = BAGeom.dist(px, py, bx, by);
        if (whole > HORIZON) {
            bx = px + (bx - px) * HORIZON / whole;
            by = py + (by - py) * HORIZON / whole;
        }
        float leg = BAGeom.dist(px, py, bx, by);
        float direct = lineCost(g, x0, y0, cs, px, py, bx, by, k);
        if (direct <= leg * (1f + saving)) return null;   // little or no cloud on the line
        for (int pass = 0; pass < 3; pass++) {
            // a route too long for the limit: searched again with cloud counted less, which gives a shorter way round
            float kk = 1f + (k - 1f) / (1 << pass);
            float[] path = search(g, x0, y0, cs, px, py, bx, by, kk);
            if (path == null) return null;
            float[] sm = smooth(g, x0, y0, cs, path, kk);
            int n = sm.length / 2;
            if (n <= 2) return null;
            float len = 0f, cost = 0f, rest = 0f;
            for (int i = 0; i + 1 < n; i++) {
                len += BAGeom.dist(sm[2 * i], sm[2 * i + 1], sm[2 * i + 2], sm[2 * i + 3]);
                float c = lineCost(g, x0, y0, cs, sm[2 * i], sm[2 * i + 1], sm[2 * i + 2], sm[2 * i + 3], k);
                cost += c;
                if (i >= 1) rest += c;
            }
            if (len > leg * (1f + maxExtra)) continue;
            if (cost > direct * (1f - saving)) return null;
            return new float[] {sm[2], sm[3], cost, rest, len, direct};
        }
        return null;
    }

    /** The cheapest way over the cells from P to B as points x0, y0, x1, y1, ... (P first, B last); null when out of the map or too big. */
    static float[] search(float[][] g, float x0, float y0, float cs, float px, float py, float bx, float by, float k) {
        int cw = g.length, ch = cw == 0 ? 0 : g[0].length;
        int pi = (int) Math.floor((px - x0) / cs), pj = (int) Math.floor((py - y0) / cs);
        int bi = (int) Math.floor((bx - x0) / cs), bj = (int) Math.floor((by - y0) / cs);
        if (pi < 0 || pj < 0 || bi < 0 || bj < 0 || pi >= cw || bi >= cw || pj >= ch || bj >= ch) return null;
        float leg = BAGeom.dist(px, py, bx, by);
        int m = Math.max(3, Math.min(15, Math.round(0.3f * leg / cs)));
        int i0 = Math.max(0, Math.min(pi, bi) - m), i1 = Math.min(cw - 1, Math.max(pi, bi) + m);
        int j0 = Math.max(0, Math.min(pj, bj) - m), j1 = Math.min(ch - 1, Math.max(pj, bj) + m);
        int bw = i1 - i0 + 1, bh = j1 - j0 + 1, total = bw * bh;
        if (total > MAX_NODES) return null;
        float[] best = new float[total];
        int[] from = new int[total];
        boolean[] done = new boolean[total];
        java.util.Arrays.fill(best, Float.MAX_VALUE);
        java.util.Arrays.fill(from, -1);
        int start = (pi - i0) * bh + (pj - j0), goal = (bi - i0) * bh + (bj - j0);
        PriorityQueue<float[]> open = new PriorityQueue<float[]>(256, new java.util.Comparator<float[]>() {
            @Override public int compare(float[] a, float[] b) { return Float.compare(a[0], b[0]); }
        });
        best[start] = 0f;
        open.add(new float[] {0f, start});
        while (!open.isEmpty()) {
            int cur = (int) open.poll()[1];
            if (done[cur]) continue;
            done[cur] = true;
            if (cur == goal) break;
            int ci = cur / bh, cj = cur % bh;
            float fc = g[ci + i0][cj + j0];
            for (int di = -1; di <= 1; di++) {
                for (int dj = -1; dj <= 1; dj++) {
                    if (di == 0 && dj == 0) continue;
                    int ni = ci + di, nj = cj + dj;
                    if (ni < 0 || nj < 0 || ni >= bw || nj >= bh) continue;
                    int nx = ni * bh + nj;
                    if (done[nx]) continue;
                    float step = cs * (di != 0 && dj != 0 ? 1.41421356f : 1f);
                    float c = best[cur] + step * (1f + (k - 1f) * 0.5f * (fc + g[ni + i0][nj + j0]));
                    if (c >= best[nx]) continue;
                    best[nx] = c;
                    from[nx] = cur;
                    float hx = (bi - i0 - ni) * cs, hy = (bj - j0 - nj) * cs;
                    open.add(new float[] {c + (float) Math.sqrt(hx * hx + hy * hy), nx});
                }
            }
        }
        if (!done[goal]) return null;
        int n = 0;
        for (int c = goal; c != -1; c = from[c]) n++;
        float[] out = new float[2 * n];
        int at = n - 1;
        for (int c = goal; c != -1; c = from[c], at--) {
            out[2 * at] = x0 + (c / bh + i0 + 0.5f) * cs;
            out[2 * at + 1] = y0 + (c % bh + j0 + 0.5f) * cs;
        }
        out[0] = px;
        out[1] = py;
        out[2 * n - 2] = bx;
        out[2 * n - 1] = by;
        return out;
    }

    /** Points past the last one a line passed that are still tried before the corner is set. */
    static final int SMOOTH_MISS = 3;

    /** The line from path point a to m holds no more cloud than the path between them. */
    static boolean clear(float[][] g, float x0, float y0, float cs, float[] path, float[] pre, int a, int m, float k) {
        float line = lineCost(g, x0, y0, cs, path[2 * a], path[2 * a + 1], path[2 * m], path[2 * m + 1], k)
                - BAGeom.dist(path[2 * a], path[2 * a + 1], path[2 * m], path[2 * m + 1]);
        return line <= (pre[m] - pre[a]) + 0.01f * cs;
    }

    /**
     * The path with the points left out that a straight line passes with no more cloud (its corners stay). Cloud is compared,
     * not cost: a path over cells is longer than a line, and that slack would let the line cut a cloud corner.
     */
    static float[] smooth(float[][] g, float x0, float y0, float cs, float[] path, float k) {
        int n = path.length / 2;
        if (n <= 2) return path;
        float[] pre = new float[n];
        for (int i = 1; i < n; i++) {
            pre[i] = pre[i - 1] + lineCost(g, x0, y0, cs, path[2 * i - 2], path[2 * i - 1], path[2 * i], path[2 * i + 1], k)
                    - BAGeom.dist(path[2 * i - 2], path[2 * i - 1], path[2 * i], path[2 * i + 1]);
        }
        float[] out = new float[2 * n];
        int count = 0, a = 0;
        out[0] = path[0];
        out[1] = path[1];
        count = 1;
        while (a < n - 1) {
            int next = a + 1;
            // the far end first (a clear run is one line), then forward from the anchor until the line stops passing
            if (a + 1 < n - 1 && clear(g, x0, y0, cs, path, pre, a, n - 1, k)) next = n - 1;
            else {
                int miss = 0;
                for (int mIdx = a + 2; mIdx < n && miss < SMOOTH_MISS; mIdx++) {
                    if (clear(g, x0, y0, cs, path, pre, a, mIdx, k)) { next = mIdx; miss = 0; }
                    else miss++;
                }
            }
            out[2 * count] = path[2 * next];
            out[2 * count + 1] = path[2 * next + 1];
            count++;
            a = next;
        }
        return java.util.Arrays.copyOf(out, 2 * count);
    }
}
