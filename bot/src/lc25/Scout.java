package lc25;

import battlecode.common.*;

/** Scouting (lc25el): which unseen part of the map this unit looks at next. Facts (the 5x5 cells some unit of ours has
 *  seen) stay in Mem; here the map is cut into sectors of 3x3 cells (15x15 tiles, at most 16), a unit sweeps one sector
 *  and tells the towers which.
 *  Why: on big maps (lc25el stage 2, rounds 61-200) 306 soldier turns a game went into scouting, 87% of them moving, and
 *  uncovered 0.92 tiles a turn; 67% headed for a cell the team had seen already (38% a tower could have told, 29% nobody
 *  could know). A scout alone within 6 steps of a cell nobody had seen uncovered 5.0 a turn. Meanwhile 6 of the 16 ruins
 *  on our half had not been seen by round 100, and towers built = ruins seen - 3.3 on both sides. */
public class Scout {
    static final int CLAIM = 50;        // rounds a sector counts as swept by whoever claimed it
    static final int KEEP = 6;          // finish my sector while within this many steps of it
    static int SW, SH, NS;
    static int[] secAt = new int[16];   // round of the newest claim (mine or heard of)
    static int[] secBad = new int[16];  // this unit: no cell there it could get to, until that round
    static int[] row = new int[12];     // bit cx of row cy: cell no unit of ours has seen as far as I know (own side only if asked)
    static int[] own = new int[12];     // cells on my side, for symmetry ownSym
    static int ownSym = -1;
    static int sec = -1, claimed = -1, mineAt;   // the sector I sweep, the one I claimed last and when
    static boolean tell;                // that claim has not reached a tower yet
    static int news;                    // towers: groups of 4 sectors with a claim not broadcast yet
    static int cell = -1, till;         // the cell I head for and the round I give it up
    static MapLocation at;              // its center
    static boolean cellOwn;
    static int noneOwn = -100;          // round of the last search that found nothing left on my side
    static final int[] POP = {0, 1, 1, 2, 1, 2, 2, 3}, LOW = {0, 0, 1, 0, 2, 0, 1, 0};

    // Cells somebody of ours must have seen, whatever this unit was told: within 8 tiles of a tower of ours (its builder
    // walked round it), within 5 of a ruin we know (somebody stood within 4 of it). lc25el, big maps, rounds 61-200: 71%
    // of 387 scouting turns headed for a cell the team had seen; 45% of those cells lay within 8 of our towers and 49%
    // within 5 of a seen ruin, of the cells nobody had seen 5% and 11%
    static int[] inf = new int[12];
    static int[] infd = new int[Mem.MAXR];   // 0 not counted yet, 1 as a ruin, 2 as a tower of ours
    static final int[] HW8 = {8, 7, 7, 7, 6, 6, 5, 3, 0}, HW5 = {5, 4, 4, 4, 3, 0};

    static void infer() {
        boolean late = G.round >= 60;   // the starting towers' surroundings take a while
        int cw = Mem.CW, ch = Mem.CH;
        for (int s = Mem.nRuin; --s >= 0; ) {
            int lv = Mem.info[s] <= 1 ? 0 : (late && Mem.owner[s] == 1 ? 2 : 1);
            if (infd[s] >= lv) continue;
            infd[s] = lv;
            MapLocation l = Mem.ruin[s];
            int[] hw = lv == 2 ? HW8 : HW5;
            int x = l.x, y = l.y, rr = hw.length - 1;
            int cy0 = (y - rr + 2) / 5;   // ne01
            if (cy0 < 0) cy0 = 0;
            for (int cy = cy0; cy < ch; cy++) {
                int dy = 5 * cy + 2 - y;
                if (dy < -rr) continue;
                if (dy > rr) break;
                int h = hw[dy < 0 ? -dy : dy], c0 = x - h + 2, c1 = x + h - 2;   // ceil((x - h - 2) / 5), floor(...)
                if (c1 < 0) continue;
                c0 = c0 <= 0 ? 0 : c0 / 5;
                c1 = c1 / 5;
                if (c1 >= cw) c1 = cw - 1;
                if (c0 <= c1) inf[cy] |= (2 << c1) - (1 << c0);
            }
        }
    }

    static void init() {
        SW = (Mem.CW + 2) / 3;
        SH = (Mem.CH + 2) / 3;
        NS = SW * SH;
        for (int k = 16; --k >= 0; ) secAt[k] = -1000;
    }

    /** the center of the cell to look at next, or null; mySide: only cells on my side of the map */
    static MapLocation target(boolean mySide) {
        int rnd = G.round;
        if (cell >= 0) {
            if (Mem.cellIsSeen(cell) || ((inf[cell / Mem.CW] >> (cell % Mem.CW)) & 1) != 0) cell = -1;
            else if (rnd > till || Jobs.isNoWay(at) || (Mem.net > 0 && Nav.inTowerRange(at))) {
                if (Mem.cellSkip == null) Mem.cellSkip = new int[Mem.NC];
                Mem.cellSkip[cell] = rnd + Plan.SCOUT_SKIP;
                cell = -1;
            } else if (sec >= 0 && claimed == sec && secAt[sec] > mineAt && away(sec) > KEEP) {
                cell = -1;   // another unit claimed it after me and I am not there yet: leave it to him
                sec = -1;
            } else if (!mySide || cellOwn) return at;
        }
        if (mySide && rnd - noneOwn < 10) return null;
        if (Clock.getBytecodesLeft() < 7500) return null;   // lc25
        rows(mySide);
        if (sec >= 0 && away(sec) <= KEEP && pickCell(sec)) return at;
        for (int tries = 3; --tries >= 0; ) {
            int k = pickSector();
            if (k < 0) break;
            if (pickCell(k)) { sec = k; return at; }
            secBad[k] = rnd + Plan.SCOUT_SKIP;
        }
        if (mySide) noneOwn = rnd;
        return null;
    }

    /** row[]: the unseen cells */
    static void rows(boolean mySide) {
        if (mySide && ownSym != Mem.sym) ownSide();
        infer();
        int cw = Mem.CW, full = (1 << cw) - 1, o = 0, w = 0;
        int[] sn = Mem.cellSeen, r = row, ow = own, in = inf;
        for (int cy = 0, ch = Mem.CH; cy < ch; cy++) {
            int v = sn[w] >>> o;
            if (o + cw > 24) v |= sn[w + 1] << (24 - o);
            v = ~(v | in[cy]) & full;
            r[cy] = mySide ? v & ow[cy] : v;
            o += cw;
            if (o >= 24) { o -= 24; w++; }
        }
    }

    /** own[]: the cells nearer my home than its mirror, a half plane cut row by row */
    static void ownSide() {
        ownSym = Mem.sym;
        MapLocation h = G.home != null ? G.home : G.here, m = Mem.mirror(h);
        int nx = 2 * (h.x - m.x), ny = 2 * (h.y - m.y), nc = h.x * h.x + h.y * h.y - m.x * m.x - m.y * m.y;
        int cw = Mem.CW, full = (1 << cw) - 1;
        for (int cy = Mem.CH; --cy >= 0; ) {
            int t = nc - ny * (5 * cy + 2), v;   // mine: nx * x >= t with x = 5 cx + 2
            if (nx == 0) v = t <= 0 ? full : 0;
            else {
                int q = Math.floorDiv(t, nx);    // nx > 0: x >= t / nx; nx < 0: x <= t / nx
                if (nx > 0) { int c = Math.floorDiv(q - 2 + 4, 5); v = c <= 0 ? full : (c >= cw ? 0 : full & ~((1 << c) - 1)); }
                else { int c = Math.floorDiv(q - 2, 5); v = c < 0 ? 0 : (c >= cw - 1 ? full : (1 << (c + 1)) - 1); }
            }
            own[cy] = v;
        }
    }

    /** steps to the sector's square of tiles */
    static int away(int k) {
        int dx = G.here.x - (k % SW * 15 + 7), dy = G.here.y - (k / SW * 15 + 7);
        if (dx < 0) dx = -dx;
        if (dy < 0) dy = -dy;
        int d = (dx > dy ? dx : dy) - 7;
        return d < 0 ? 0 : d;
    }

    /** the sector with the most unseen cells for the rounds it takes: the way there and two steps a cell; one that
     *  another unit claimed in the last CLAIM rounds counts a third */
    static int pickSector() {
        int rnd = G.round, best = 0, bk = -1, hx = G.here.x - 7, hy = G.here.y - 7, sw = SW, ch = Mem.CH;
        int[] r = row, p = POP;
        for (int sy = SH; --sy >= 0; ) {
            int y0 = sy * 3, r0 = r[y0], r1 = y0 + 1 < ch ? r[y0 + 1] : 0, r2 = y0 + 2 < ch ? r[y0 + 2] : 0;
            if ((r0 | r1 | r2) == 0) continue;
            int dy = hy - sy * 15;
            if (dy < 0) dy = -dy;
            for (int sx = sw; --sx >= 0; ) {
                int sh = sx * 3, u = p[(r0 >> sh) & 7] + p[(r1 >> sh) & 7] + p[(r2 >> sh) & 7];
                if (u == 0) continue;
                int k = sy * sw + sx;
                if (secBad[k] > rnd) continue;
                int d = hx - sx * 15;
                if (d < 0) d = -d;
                if (dy > d) d = dy;
                d -= 4;
                if (d < 0) d = 0;
                int s = 1000 * u / (d + 2 * u + 4);
                if (rnd - secAt[k] < CLAIM && k != claimed) s /= 3;
                if (s > best) { best = s; bk = k; }
            }
        }
        return bk;
    }

    /** the nearest unseen cell of sector k (row[]) becomes my target; false if none is left */
    static boolean pickCell(int k) {
        int cx0 = k % SW * 3, cy0 = k / SW * 3, cy1 = Math.min(cy0 + 3, Mem.CH), hx = G.here.x, hy = G.here.y, rnd = G.round;
        int best = 1 << 30, bc = -1, bx = 0, by = 0;
        int[] skip = Mem.cellSkip;
        for (int cy = cy0; cy < cy1; cy++) {
            for (int b = (row[cy] >> cx0) & 7; b != 0; b &= b - 1) {
                int cx = cx0 + LOW[b], c = cy * Mem.CW + cx;
                if (skip != null && skip[c] > rnd) continue;
                int x0 = cx * 5, y0 = cy * 5, x = (x0 + Math.min(x0 + 4, G.W - 1)) >> 1, y = (y0 + Math.min(y0 + 4, G.H - 1)) >> 1;
                int dx = x - hx, dy = y - hy;
                if (dx < 0) dx = -dx;
                if (dy < 0) dy = -dy;
                int s = dx > dy ? dx * 8 + dy : dy * 8 + dx;   // steps, then the straighter one
                if (s < best) { best = s; bc = c; bx = x; by = y; }
            }
        }
        if (bc < 0) return false;
        cell = bc;
        at = new MapLocation(bx, by);
        till = rnd + 12 + best / 4;
        cellOwn = Mem.mineSide(at);
        return true;
    }

    // ---------------- messages: [type 4][group 2][-- 2][4 ages of 6 bits: rounds since the claim, 63 none] ----------------

    /** a unit on a scouting job claims its sector (again after half the time); the message for the tower, or 0 */
    static int claimOut() {
        if (sec < 0 || !(Jobs.job == Plan.SCOUT || (Jobs.job == Plan.EXPLORE && cell >= 0 && at.equals(Jobs.tgt)))) return 0;
        if (sec != claimed || G.round - mineAt > CLAIM / 2) {
            claimed = sec;
            mineAt = G.round;
            secAt[sec] = mineAt;
            tell = true;
        }
        return tell ? msg(sec >> 2) : 0;
    }

    static int msg(int g) {
        int v = (Comms.SECTOR << 28) | (g << 26);
        for (int j = 4; --j >= 0; ) {
            int k = 4 * g + j, a = k < NS ? G.round - secAt[k] : 63;
            v |= (a > 63 ? 63 : a) << (6 * j);
        }
        return v;
    }

    /** group g's message if one of its sectors is taken, else 0 */
    static int msgIf(int g) {
        for (int j = 4; --j >= 0; ) {
            int k = 4 * g + j;
            if (k < NS && G.round - secAt[k] < CLAIM) return msg(g);
        }
        return 0;
    }

    static void hear(int v, int sent) {
        int g = (v >>> 26) & 3;
        for (int j = 4; --j >= 0; ) {
            int a = (v >>> (6 * j)) & 63, k = 4 * g + j;
            if (a == 63 || k >= NS || sent - a <= secAt[k]) continue;
            secAt[k] = sent - a;
            news |= 1 << g;
        }
    }
}
