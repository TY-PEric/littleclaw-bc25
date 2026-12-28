package lc25;

import battlecode.common.*;

/** Where another resource pattern fits, on all of the map this soldier has seen (lc25eo). Soldier.srpSite looks at the places within 6-10
 *  steps; at rounds 80-200 a third of our soldiers on big and medium maps found nothing there and explored or painted plain ground, while
 *  16 (big) and 6 (medium) more patterns would have fitted on our side. By rows of bits: a centre needs a 5x5 without wall, ruin,
 *  enemy paint, none of the latter within FRONT, 5+ from free ruins and enemy towers, and agrees with every pattern begun or done
 *  (offsets 0 or 4 in both axes, or 3 and 4). About 7000 bytecodes, in two turns. */
public class Site {
    static final int R = 20, FRONT = 3, GAP = 5, MATE = 6, UNSEEN = 12;
    static final boolean BLIND = true;     // with nothing else: places with up to 12 tiles I have not seen
    static long[] c;            // row y + 5: the centres where one fits
    static int y0, y1, stage, at, next;       // rows looked at, how far the search is, the round it began, no new search before
    static MapLocation from;

    /** the place to go to, or null (none, or not yet: the search takes two or three turns). stage: 0 idle, 1 the seen places
     *  are in c, 2 none of those was any good, 3 the places with tiles not seen are in c */
    static MapLocation find() {
        if (stage != 0 && (G.round - at > 3 || G.cheb(from, G.here) > 3)) stage = 0;
        if (stage == 0) {
            if (G.round < next || Clock.getBytecodesLeft() < 9000) return null;   // ne05
            rows(false);
            stage = 1;
            at = G.round;
            from = G.here;
        } else if (stage == 2) {
            if (Clock.getBytecodesLeft() < 9000) return null;   // ne05
            rows(true);
            stage = 3;
        }
        if (Clock.getBytecodesLeft() < 5500) return null;   // ne05
        MapLocation l = pick();
        if (l != null) { stage = 0; return l; }
        if (stage == 1 && BLIND) { stage = 2; return null; }
        stage = 0;
        next = G.round + GAP;
        return null;
    }

    // ---- the place an exploring soldier walks to
    static MapLocation t;
    static int tAt;

    static MapLocation target() {
        if (t != null && (G.round - tAt > 40 || Jobs.isNoWay(t) || (Mem.net > 0 && Nav.inTowerRange(t)))) { Soldier.skipSrp(t, 100); t = null; }
        if (t != null) return t;
        MapLocation s = find();
        if (s != null) { t = s; tAt = G.round; }
        return s;
    }

    /** the place I was walking to, once all of it is seen and still good; it is dropped as soon as something is in its way */
    static MapLocation ready() throws GameActionException {
        if (t == null) return null;
        int x = t.x, y = t.y;
        if (Pat.win(Mem.bbBad, x - 2, y) != 0) {
            if ((Pat.win(Mem.bbE, x - 2, y) | Pat.win(Mem.bbWall, x - 2, y)) != 0) t = null;
            return null;
        }
        MapLocation l = t;
        t = null;
        return ((Mem.bbC[y] >>> x) & 1) != 0 || !Soldier.frontOk(l) || Pat.clash(x, y, Pat.good(x, y)) ? null : l;
    }

    static void rows(boolean blind) {
        int H = G.H, hy = G.here.y, hx = G.here.x;
        if (c == null) c = new long[H + 10];
        y0 = hy - R < 2 ? 2 : hy - R;
        y1 = hy + R > H - 3 ? H - 3 : hy + R;
        long all = G.W == 64 ? -1L : (1L << G.W) - 1;
        long[] bad = Mem.bbBad, wall = Mem.bbWall, en = Mem.bbE, r = c;
        long a = 0, b = 0, m = 0, d = 0, e;
        for (int y = y0 - 2; y <= y1 + 2; y++) {
            e = (blind ? ~(wall[y] | en[y]) : ~bad[y]) & all;
            e &= e << 1 & e >>> 1;
            e &= e << 1 & e >>> 1;
            r[y + 3] = a & b & m & d & e;       // row y - 2: written at (y - 2) + 5
            a = b;
            b = m;
            m = d;
            d = e;
        }
        // enemy paint within FRONT
        for (int y = y0 - FRONT < 0 ? 0 : y0 - FRONT, z = y1 + FRONT >= H ? H - 1 : y1 + FRONT; y <= z; y++) {
            long v = en[y];
            if (v == 0) continue;
            d = v | v << 1 | v >>> 1;
            d |= d << 2 | d >>> 2;
            d = ~d;
            for (int k = y + 5 - FRONT, q = y + 5 + FRONT; k <= q; k++) r[k] &= d;
        }
        // patterns of ours, begun (their centre is marked) or done
        long[] bk = Mem.bbK, bc = Mem.bbC;
        for (int y = y0 - 4 < 0 ? 0 : y0 - 4, z = y1 + 4 >= H ? H - 1 : y1 + 4; y <= z; y++) {
            long k = bk[y] | bc[y];
            if (k == 0) continue;
            long m4 = k << 1 | k >>> 1 | k << 2 | k >>> 2, m0 = m4 | k << 3 | k >>> 3, m3 = ~(m0 | k), m1 = m3 & ~(k << 4 | k >>> 4);
            m4 = ~m4;
            r[y + 1] &= m4;
            r[y + 2] &= m3;
            r[y + 3] &= m1;
            r[y + 4] &= m1;
            r[y + 5] &= ~(m0 | bc[y]);
            r[y + 6] &= m1;
            r[y + 7] &= m1;
            r[y + 8] &= m3;
            r[y + 9] &= m4;
        }
        // lc25eo: the forges' rings: only the places that agree with them
        for (int i = 0; i < 2; i++) {
            int s = i == 0 ? Keep.f0 : Keep.f1;
            if (s < 0) continue;
            int x = Mem.ruin[s].x, y = Mem.ruin[s].y;
            if (y < y0 - 4 || y > y1 + 4) continue;
            for (int k = 0; k < 9; k++) r[y + 1 + k] &= ~((long) (511 & ~Soldier.RING_OK[1][k]) << x >>> 4);
        }
        // free ruins and enemy towers keep 4 around them
        for (int s = Mem.nRuin; --s >= 0; ) {
            if (Mem.owner[s] == 1) continue;
            MapLocation l = Mem.ruin[s];
            int x = l.x, y = l.y;
            if (y < y0 - 4 || y > y1 + 4) continue;
            long w = ~(511L << x >>> 4);
            for (int k = y + 1, q = y + 9; k <= q; k++) r[k] &= w;
        }
    }

    /** a place not all seen: right tiles among the seen ones; -1: more than UNSEEN not seen, or more than 12 beyond the middle */
    static int blindGood(int x, int y) {
        x -= 2;
        int un = Integer.bitCount(Pat.win(Mem.bbBad, x, y));
        if (un > 12 && (UNSEEN <= 12 || Plan.theirHalf(new MapLocation(x + 2, y)))) return -1;
        return Integer.bitCount(Pat.win(Mem.bbS, x, y) & Pat.SRP | Pat.win(Mem.bbP, x, y) & ~Pat.SRP);
    }

    /** the best of them: steps to it and tiles still to paint, a nearer soldier of ours in sight counts MATE */
    static MapLocation pick() {
        int hx = G.here.x, hy = G.here.y, best = 1 << 20, bx = -1, by = -1;
        long[] r = c;
        char[] skip = Soldier.srpSkip;
        RobotInfo[] rs = Mem.robots;
        for (int i = 0; i <= 2 * R; i++) {
            int dy = (i & 1) == 0 ? i >> 1 : -(i + 1 >> 1), y = hy + dy;
            if (dy < 0) dy = -dy;
            if (dy >= best) break;
            if (y < y0 || y > y1) continue;
            long v = r[y + 5];
            if (v == 0) continue;
            for (int n = 4; --n >= 0; ) {       // the nearest to the right and left, on the 4-grid (our ground is painted in its colours) and any
                long u = n < 2 ? v : (y & 3) == 2 ? v & Soldier.GRIDX : 0;
                u = (n & 1) == 0 ? u >>> hx : u << 63 - hx;
                if (u == 0) continue;
                int dx = (n & 1) == 0 ? Long.numberOfTrailingZeros(u) : -Long.numberOfLeadingZeros(u), x = hx + dx, d = dx < 0 ? -dx : dx;
                if (dy > d) d = dy;
                if (d >= best || (skip != null && skip[y * G.W + x] > G.round)) continue;
                int g = stage == 3 ? blindGood(x, y) : Pat.good(x, y);
                if (g < 0) continue;
                d += 25 - g;
                if (d >= best) continue;
                int q = d - 25 + g;
                for (int k = rs.length; --k >= 0; ) {
                    RobotInfo t = rs[k];
                    if (t.type != UnitType.SOLDIER || t.team != G.me) continue;
                    int ax = t.location.x - x, ay = t.location.y - y;
                    if (ax < 0) ax = -ax;
                    if (ay < 0) ay = -ay;
                    if (ax < q && ay < q) d += MATE;
                }
                if (d < best) { best = d; bx = x; by = y; }
            }
            if (Clock.getBytecodesLeft() < 2500) break;   // ne05
        }
        return bx < 0 ? null : new MapLocation(bx, by);
    }
}
