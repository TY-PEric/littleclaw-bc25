package lc25;

import battlecode.common.*;

/** Patterns without paid marks (lc25el). markTowerPattern and markResourcePattern cost 25 paint each: against the
 *  champion on big maps lc25ei paid for 11.5 tower and 7.3 resource pattern markings a game by round 200, a tenth of its
 *  soldiers' paint; the champion and Kragle pay for none. It also cost time: a soldier walked to within r2 2 to mark
 *  before it painted, and of the free ruins seen first by one of our soldiers 22% had our first tile within 3 rounds, of
 *  the champion's 90%. The type going up on a free ruin is read off our paint on its 5x5 (every tile of the border tells a
 *  paint tower from a money tower), and a resource pattern is claimed with one mark on its centre (rc.mark: free, no
 *  cooldown, within r2 2) once that tile has our secondary paint.
 *  Windows: the 5x5 around a centre as 25 bits, bit 5 * (dy + 2) + dx + 2; the four patterns are symmetric, so the
 *  engine's constants (bit 5 * (dx + 2) + dy + 2) read the same this way. */
public class Pat {
    static final int FULL = (1 << 25) - 1, RING = FULL & ~(1 << 12);   // RING: without the centre (the ruin)
    static final int PAINT = GameConstants.PAINT_TOWER_PATTERN, MONEY = GameConstants.MONEY_TOWER_PATTERN,
            DEF = GameConstants.DEFENSE_TOWER_PATTERN, SRP = GameConstants.RESOURCE_PATTERN;
    static final int[] OF = {PAINT, MONEY, DEF};   // by type code (Mem.typeCode)
    static final int[] HW9 = {0, 2, 2, 3, 2, 2, 0};   // a soldier's reach (r2 9): half-width of the rows -3 .. 3

    /** the 5x5 with left column x and middle row y of a row board (x >= 0, y >= 2, inside the map) */
    static int win(long[] b, int x, int y) {
        return (int) (b[y - 2] >>> x) & 31 | ((int) (b[y - 1] >>> x) & 31) << 5 | ((int) (b[y] >>> x) & 31) << 10
                | ((int) (b[y + 1] >>> x) & 31) << 15 | ((int) (b[y + 2] >>> x) & 31) << 20;
    }

    static boolean inside(MapLocation c) {
        return c.x >= 2 && c.y >= 2 && c.x + 2 < G.W && c.y + 2 < G.H;
    }

    /** the tiles of the 5x5 whose centre is (ox, oy) from me that lie in the disc with half-widths hw (rows -R .. R) */
    static int disc(int[] hw, int R, int ox, int oy) {
        int m = 0, a = oy + 2 + R;
        for (int d = 5; --d >= 0; a--) {
            m <<= 5;
            if (a < 0 || a > 2 * R) continue;
            int q = hw[a], lo = 2 - q - ox, hi = 2 + q - ox;
            if (lo < 0) lo = 0;
            if (hi > 4) hi = 4;
            if (lo <= hi) m |= (2 << hi) - (1 << lo);
        }
        return m;
    }

    /** the bit of m nearest to offset (px, py) from the centre */
    static int nearest(int m, int px, int py) {
        int best = 0, bd = 1 << 30;
        px += 2;
        py += 2;
        for (; m != 0; m &= m - 1) {
            int k = Integer.numberOfTrailingZeros(m), dx = k % 5 - px, dy = k / 5 - py, d = dx * dx + dy * dy;
            if (d < bd) { bd = d; best = m & -m; }
        }
        return best;
    }

    // ---------------- the state of one pattern ----------------
    static int wrong, en, unk, sec;   // tiles to paint, with enemy paint, not seen yet; the pattern's secondary tiles

    /** look at pattern pat around (x, y) by memory, on the tiles of area (RING for towers, FULL for resource patterns) */
    static void look(int x, int y, int pat, int area) {
        x -= 2;
        first = 0;
        int s = win(Mem.bbS, x, y), p = win(Mem.bbP, x, y), b = win(Mem.bbBad, x, y) & area;
        en = b == 0 ? 0 : win(Mem.bbE, x, y) & area;
        unk = b & ~en;
        sec = pat;
        wrong = area & ~(s & pat | p & ~pat | b);
    }

    /** the empty tiles of the ring around free ruin l */
    static int empties(MapLocation l) {
        int x = l.x - 2, y = l.y;
        return inside(l) ? RING & ~(win(Mem.bbS, x, y) | win(Mem.bbP, x, y) | win(Mem.bbBad, x, y)) : 0;
    }

    // ---------------- which tower ----------------
    /** the type this unit builds at free ruin slot s, + 1 (0: not decided), and when it said so */
    static int[] typ = new int[Mem.MAXR], typR = new int[Mem.MAXR];
    static final int TYPE_KEEP = 40;   // rounds my own choice stands while nothing is painted yet

    /** lc25em: the tiles only one type paints in the secondary colour: the corners (paint tower), the eight beside the
     *  corners (money), the four next to the ruin (defense) */
    static final int[] ONLY = {PAINT & ~MONEY & ~DEF & RING, MONEY & ~PAINT & ~DEF & RING, DEF & ~PAINT & ~MONEY & RING};
    static int lead;    // by how many of those tiles the type last read leads
    static int first;   // tiles that would tell the type of the tower going up, while none of them lies

    /** the tower type our secondary paint in a window says, or -1 while it does not tell. mine: my own choice (-1 none),
     *  kept unless another type leads it by two tiles. lc25em: only tiles that belong to one type count. Many maps start
     *  with our primary paint round the first ruins, and a paint tower has 16 primary tiles of 24, a money tower 8: lc25el
     *  counted every right tile, took such ruins for paint towers going up and built paint or defense towers among its
     *  first four in 19 of 52 big and medium maps against the champion (won 5 of them, 22 of the other 33). */
    static int read(int s, int mine) {
        int a = Integer.bitCount(s & ONLY[0]), b = Integer.bitCount(s & ONLY[1]), d = Integer.bitCount(s & ONLY[2]);
        int t = 1, best = b, next = a;
        if (a > b) { t = 0; best = a; next = b; }
        if (d > best) { next = best; best = d; t = 2; }
        else if (d > next) next = d;
        lead = best - next;
        if (mine >= 0 && best - (mine == 0 ? a : (mine == 1 ? b : d)) < 2) t = mine;
        else if (lead == 0) return -1;
        return t == 0 && a < 3 && G.rc.getNumberTowers() < Plan.PAINT_FROM ? -1 : t;   // the first new towers are money
    }

    /** the type I build at free ruin s: my own choice unless our paint there says another, else the plan's */
    static int typeFor(int s, MapLocation ru) {
        int mine = G.round - typR[s] <= TYPE_KEEP ? typ[s] - 1 : -1, sw = win(Mem.bbS, ru.x - 2, ru.y), t = read(sw, mine);
        if (t < 0) t = Mem.typeCode(Plan.towerType(G.rc.getNumberTowers(), ru));
        typ[s] = t + 1;
        typR[s] = G.round;
        return t;
    }

    /** the type a passing soldier paints for at free ruin s */
    static int typeOf(int s) {
        if (Mem.stN[s] > 0 && Mem.stT[s] >= 0) return Mem.stT[s];
        return typ[s] > 0 && G.round - typR[s] <= TYPE_KEEP ? typ[s] - 1 : Plan.expectType();
    }

    // ---------------- resource patterns ----------------
    /** [oy + 4] bit ox + 4 set: two resource patterns whose centres are (ox, oy) apart disagree on a shared tile. Only
     *  offsets 0 or 4 in both axes, and (3, 4) / (4, 3), agree (GameConstants.RESOURCE_PATTERN, worked out offline) */
    static final int[] CLASH = {108, 254, 511, 511, 238, 511, 511, 254, 108};

    /** right tiles of the resource pattern around (x, y) by memory; -1: it cannot be (enemy paint, wall, ruin); 24 when it
     *  is not all seen */
    static int good(int x, int y) {
        x -= 2;
        int b = win(Mem.bbBad, x, y);
        if (b != 0) return (win(Mem.bbE, x, y) | win(Mem.bbWall, x, y)) != 0 ? -1 : 24;
        return Integer.bitCount(win(Mem.bbS, x, y) & SRP | win(Mem.bbP, x, y) & ~SRP);
    }

    /** a pattern of ours whose centre is marked disagrees with one at (x, y) on a shared tile, and it is active or further
     *  along (good right tiles here; the lower tile index on a tie) */
    static boolean clash(int x, int y, int good) {
        long[] bk = Mem.bbK, bc = Mem.bbC;
        int y1 = y + 4 < G.H ? y + 4 : G.H - 1;
        for (int yy = y > 4 ? y - 4 : 0; yy <= y1; yy++) {
            long r = bk[yy];
            if (r == 0) continue;
            for (int m = (int) (x >= 4 ? r >>> (x - 4) : r << (4 - x)) & CLASH[yy - y + 4]; m != 0; m &= m - 1) {
                int kx = x - 4 + Integer.numberOfTrailingZeros(m);
                if (((bc[yy] >>> kx) & 1) != 0) return true;
                if (kx < 2 || yy < 2 || kx + 2 >= G.W || yy + 2 >= G.H) continue;
                int g = good(kx, yy);
                if (g > good || (g == good && (yy < y || (yy == y && kx < x)))) return true;
            }
        }
        return false;
    }

    /** the tile lies in the 5x5 of one of our resource patterns, begun or done */
    static boolean inSrp(int x, int y) {
        long[] bk = Mem.bbK;
        long m = x >= 2 ? 31L << (x - 2) : 31L >>> (2 - x);
        int y1 = y + 2 < G.H ? y + 2 : G.H - 1;
        for (int yy = y > 2 ? y - 2 : 0; yy <= y1; yy++) if ((bk[yy] & m) != 0) return true;
        return false;
    }

    /** [dx + 4]: the columns of a window that a 5x5 whose centre is dx columns to the right shares with it */
    static final int[] COLS = {1082401, 3247203, 7576807, 16236015, FULL, 32472030, 30307228, 25977624, 17318416};

    /** lc25em: the tiles of the 5x5 around (x, y) that pattern pat wants in another colour than an active resource pattern
     *  of ours lying over them. lc25el broke 48 of its own finished patterns a big-map game (the champion 18): two
     *  patterns overlapped, the one short of a tile was "begun", so every soldier passing by painted that tile and broke
     *  the other; each round of it cost 200 chips and the 50 rounds a pattern waits before it pays. */
    static int held(int x, int y, int pat) {
        long[] bc = Mem.bbC;
        int w = 0, y1 = y + 4 < G.H ? y + 4 : G.H - 1;
        for (int yy = y > 4 ? y - 4 : 0; yy <= y1; yy++) {
            long r = bc[yy];
            if (r == 0) continue;
            for (int m = (int) (x >= 4 ? r >>> (x - 4) : r << (4 - x)) & 511; m != 0; m &= m - 1) {
                int k = Integer.numberOfTrailingZeros(m), sh = 5 * (yy - y) + k - 4;
                w |= COLS[k] & (sh >= 0 ? (FULL << sh) & ((SRP << sh) ^ pat) : (FULL >> -sh) & ((SRP >> -sh) ^ pat));
            }
        }
        return w;
    }

    static final int[] ROWS = {1, 33, 1057, 33825, 1082401, 1082400, 1082368, 1081344, 1048576};   // [dy + 4]: bit 5 r for the rows r both share

    /** the tiles of the 5x5 around (x, y) that lie in the 5x5 of one of our resource patterns, as a window */
    static int srpTiles(int x, int y) {
        long[] bk = Mem.bbK;
        int w = 0, y1 = y + 4 < G.H ? y + 4 : G.H - 1;
        for (int yy = y > 4 ? y - 4 : 0; yy <= y1; yy++) {
            long r = bk[yy];
            if (r == 0) continue;
            for (int m = (int) (x >= 4 ? r >>> (x - 4) : r << (4 - x)) & 511; m != 0; m &= m - 1) {
                int dx = Integer.numberOfTrailingZeros(m) - 4;
                w |= (dx >= 0 ? (31 << dx) & 31 : 31 >> -dx) * ROWS[yy - y + 4];
            }
        }
        return w;
    }
}
