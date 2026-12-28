package lc25;

import battlecode.common.*;

/** lc25eo: where a splash pays most. A splash costs 50 paint and five turns wherever it lands; walking while it cools is free, and
 *  a unit may step and splash in the same turn. The job only says where to go when nothing near is worth a splash. Before (rounds
 *  200-350, medium maps, against the champion): 4.25 enemy tiles a splash where 5.65 were in reach and 7.84 after one step. */
public class Aim {
    static final int MIN = 3;    // fewest enemy tiles worth a splash
    static final int GOOD = 5;   // taken at once
    static final int FAR = 3;    // so many more a few steps away are worth the walk
    static final int TRIP = 4;   // fewest on a refill trip

    // 7x7 around me packed in a long, bit (dy + 3) * 7 + dx + 3: the centres in reach (r2 4) from here, and after a step in each of G.DIRS
    static final long HERE = 282524582912L;
    static final long[] STEP = {36163146612736L, 72326293225472L, 565049165824L, 4414446608L, 2207223304L, 1103611652L, 141262291456L, 18081573306368L};

    static final long[] p0 = new long[16], p1 = new long[16], p2 = new long[16], p3 = new long[16], al = new long[16];
    static final long[] r0 = new long[16], r1 = new long[16], r2 = new long[16], r3 = new long[16];   // the same for the rings only
    static int base;             // the map row of index 0 in all of these
    static final long[] ring = new long[64];   // enemy paint on the 5x5 of the free ruins in sight, by map row
    static int nRing, rLo, rHi;   // their tiles, and the rows of centres that take one
    static MapLocation goal;     // the centre I walk to, the enemy tiles it takes, how near I got and when
    static int lev, goalBest, goalR;
    static int badX = -9, badY = -9, badUntil;   // a centre I could not get to
    static int fv, fx, fy;       // what find found

    /** enemy tiles of the 3x3 around every x of rows lo..hi, as four bit planes: rows of bits added three by three */
    static void planes(long[] b, int lo, int hi, boolean rings) {
        int H = G.H;
        long[] q0 = p0, q1 = p1, q2 = p2, q3 = p3;
        if (rings) { q0 = r0; q1 = r1; q2 = r2; q3 = r3; }
        long a = lo > 0 ? b[lo - 1] : 0, l = a << 1, r = a >>> 1;
        long ha = a ^ l ^ r, ga = a & l | r & (a | l);
        a = b[lo]; l = a << 1; r = a >>> 1;
        long hb = a ^ l ^ r, gb = a & l | r & (a | l);
        for (int y = lo, i = lo - base; y <= hi; i++) {
            a = ++y < H ? b[y] : 0; l = a << 1; r = a >>> 1;
            long hc = a ^ l ^ r, gc = a & l | r & (a | l), x = ha ^ hb, c1 = ha & hb | hc & x, z = ga ^ gb, t1 = ga & gb | gc & z, t0 = z ^ gc, c2 = t0 & c1;
            q0[i] = x ^ hc;
            q1[i] = t0 ^ c1;
            q2[i] = t1 ^ c2;
            q3[i] = t1 & c2;
            ha = hb; ga = gb; hb = hc; gb = gc;
        }
    }

    /** the centres allowed in rows lo..hi, columns hx - d .. hx + d: on the map, no secondary paint of ours within r2 4 (a splash is all
     *  primary) */
    static void allow(int lo, int hi, int d) {
        base = lo;
        long[] s = Mem.bbS, m = al;
        int H = G.H, hx = G.here.x, w = d + 2;
        long full = (1L << G.W) - 1, col = hx >= w ? (2L << 2 * w) - 1 << hx - w : (2L << 2 * w) - 1 >>> w - hx, any = 0;
        for (int y = hi + 2 < H ? hi + 2 : H - 1, z = lo > 2 ? lo - 2 : 0; y >= z; y--) any |= s[y];
        sec = (any & col) != 0;
        if (!sec) for (int i = hi - lo; i >= 0; i--) m[i] = full;
        else mask(s, lo, hi);
        if (G.round < badUntil) cut(badX, badY, lo, hi);
    }

    static boolean sec;   // secondary paint of ours about: some centres were left out

    static void mask(long[] s, int lo, int hi) {
        int H = G.H;
        long full = (1L << G.W) - 1, a = lo > 1 ? s[lo - 2] : 0, b = lo > 0 ? s[lo - 1] : 0, c = s[lo], e = lo + 1 < H ? s[lo + 1] : 0;
        long[] m = al;
        for (int y = lo, i = 0; y <= hi; y++, i++) {
            long f = y + 2 < H ? s[y + 2] : 0, n = b | c | e;
            m[i] = ~(n | n << 1 | n >>> 1 | c << 2 | c >>> 2 | a | f) & full;
            a = b; b = c; c = e; e = f;
        }
    }

    static final long[] ks = new long[64];

    /** the mask again, with only the secondary paint that is in use: patterns begun or done with no enemy tile in them, the rings of free ruins the enemy
     *  has not painted on, those of money towers with a soldier of ours beside them (Keep) */
    static void loosen(int lo, int hi) {
        int H = G.H, a = lo > 2 ? lo - 2 : 0, z = hi + 2 < H ? hi + 2 : H - 1;
        long[] q = ks, K = Mem.bbK, C = Mem.bbC, E = Mem.bbE, s = Mem.bbS;
        for (int y = z; y >= a; y--) q[y] = 0;
        for (int y = a > 4 ? a - 2 : 2, w = z + 2 < H - 2 ? z + 2 : H - 3; y <= w; y++) {
            long c = K[y] | C[y];
            if (c == 0) continue;
            long e = E[y - 2] | E[y - 1] | E[y] | E[y + 1] | E[y + 2];
            if (e != 0) {
                e |= e << 1 | e >>> 1;
                if ((c &= ~(e | e << 1 | e >>> 1)) == 0) continue;
            }
            c |= c << 1 | c >>> 1;
            c |= c << 1 | c >>> 1;
            for (int j = y - 2 > a ? y - 2 : a, m = y + 2 < z ? y + 2 : z; j <= m; j++) q[j] |= c;
        }
        for (int k = Mem.nFr; --k >= 0; ) {
            int f = Mem.frS[k];
            if (Mem.owner[f] == 0 && Mem.dirty[f] == 0) square(Mem.ruin[f], a, z);
        }
        RobotInfo[] rs = Mem.robots;
        for (int k = rs.length; --k >= 0; ) {
            RobotInfo t = rs[k];
            if (t.type.moneyPerTurn == 0 || t.team != G.me) continue;
            for (int i = rs.length; --i >= 0; )
                if (rs[i].type == UnitType.SOLDIER && rs[i].team == G.me && rs[i].location.distanceSquaredTo(t.location) <= 8) { square(t.location, a, z); break; }
        }
        for (int y = z; y >= a; y--) q[y] &= s[y];
        mask(q, lo, hi);
        if (G.round < badUntil) cut(badX, badY, lo, hi);
    }

    static void square(MapLocation l, int a, int z) {
        long m = 31L << l.x - 2;
        for (int y = l.y - 2 > a ? l.y - 2 : a, w = l.y + 2 < z ? l.y + 2 : z; y <= w; y++) ks[y] |= m;
    }

    /** from afar: not next to an enemy tower (the pathing stops at the edge of its range), nor next to another splasher of ours */
    static void afar(int lo, int hi) {
        for (int k = Mem.net; --k >= 0; ) cut(Mem.et[k].x, Mem.et[k].y, lo, hi);
        if (mateR != G.round) mates();
        for (int k = nMate; --k >= 0; ) cut(mate[k].x, mate[k].y, lo, hi);
    }

    /** any enemy paint within d tiles of me, by memory */
    static boolean any(int d) {
        long[] b = Mem.bbE;
        long a = 0;
        int x = G.here.x, y = G.here.y + d, z = y - 2 * d;
        if (y >= G.H) y = G.H - 1;
        if (z < 0) z = 0;
        for (; y >= z; y--) a |= b[y];
        return (a & (x >= d ? (2L << 2 * d) - 1 << x - d : (2L << 2 * d) - 1 >>> d - x)) != 0;
    }

    static final MapLocation[] mate = new MapLocation[4];   // splashers of ours in sight: what lies around them is theirs
    static int nMate, mateR = -1;

    static void mates() {
        mateR = G.round;
        nMate = 0;
        RobotInfo[] rs = Mem.robots;
        for (int k = rs.length; --k >= 0; )
            if (rs[k].type == UnitType.SPLASHER && rs[k].team == G.me && rs[k].paintAmount >= 50) {
                mate[nMate] = rs[k].location;
                if (++nMate == 4) return;
            }
    }

    static void cut(int x, int y, int lo, int hi) {
        if (y < lo - 1 || y > hi + 1) return;
        long c = ~(x > 0 ? 7L << x - 1 : 3L);
        for (int j = y > lo ? y - 1 : lo, z = y < hi ? y + 1 : hi; j <= z; j++) al[j - lo] &= c;
    }

    /** the centre with the most enemy tiles (at least fv + 1 of the call), the nearest of them. u: the packed 7x7 of centres in reach, or 0:
     *  all up to d tiles away */
    static void find(int lo, int hi, long u, int d, boolean rings) {
        int hx = G.here.x, hy = G.here.y, fd = 0;
        long win = hx >= d ? (2L << 2 * d) - 1 << hx - d : (2L << 2 * d) - 1 >>> d - hx, right = -1L << hx;
        long[] q0 = p0, q1 = p1, q2 = p2, q3 = p3, m = al;
        if (rings) { q0 = r0; q1 = r1; q2 = r2; q3 = r3; }
        for (int i = hi - base, z = lo - base; i >= z; i--) {
            int dy = base + i - hy;
            long c;
            if (u != 0) {
                c = u >>> (dy + 3) * 7 & 127;
                c = hx >= 3 ? c << hx - 3 : c >>> 3 - hx;
                c &= m[i];
            } else c = win & m[i];
            int v = 0;
            long t = c & q3[i];
            if (t != 0) {
                v = 8; c = t;
                if ((t = c & q0[i]) != 0) { v = 9; c = t; }
            } else {
                if ((t = c & q2[i]) != 0) { v = 4; c = t; }
                if ((t = c & q1[i]) != 0) { v += 2; c = t; }
                if ((t = c & q0[i]) != 0) { v++; c = t; }
            }
            if (v < fv || v == 0 || v == fv && fd == 0) continue;
            long a = c & right, b = c & ~right;
            int r = a == 0 ? 99 : Long.numberOfTrailingZeros(a) - hx, l = b == 0 ? 99 : hx - 63 + Long.numberOfLeadingZeros(b);
            int dx = r <= l ? r : l, g = dy < 0 ? -dy : dy;
            if (dx > g) g = dx;
            if (v > fv || g < fd) { fv = v; fd = g + 1; fx = r <= l ? hx + r : hx - l; fy = base + i; }
        }
    }

    static int count(int x, int y) {
        long[] b = Mem.bbE;
        int[] P = Micro.POP3;
        return P[(int) (b[y] << 1 >>> x) & 7] + (y > 0 ? P[(int) (b[y - 1] << 1 >>> x) & 7] : 0) + (y + 1 < G.H ? P[(int) (b[y + 1] << 1 >>> x) & 7] : 0);
    }

    /** the enemy tiles on the 5x5 of the free ruins in sight; how many */
    static void rings(int lo, int hi) {
        nRing = 0;
        rLo = hi + 1;
        rHi = lo - 1;
        boolean clear = true;
        for (int k = Mem.nFr; --k >= 0; ) {
            int s = Mem.frS[k];
            if (Mem.owner[s] != 0 || Mem.dirty[s] == 0) continue;
            int x = Mem.ruin[s].x, y = Mem.ruin[s].y;
            if (y + 3 < lo || y - 3 > hi) continue;
            if (clear) { clear = false; for (int j = hi + 1; j >= lo; j--) ring[j] = 0; if (lo > 0) ring[lo - 1] = 0; }
            if (y - 3 < rLo) rLo = y - 3 < lo ? lo : y - 3;
            if (y + 3 > rHi) rHi = y + 3 > hi ? hi : y + 3;
            long m = 31L << x - 2;
            for (int j = y - 2 < lo - 1 ? lo - 1 : y - 2, z = y + 2 > hi + 1 ? hi + 1 : y + 2; j <= z; j++) {
                if (j < 0 || j >= G.H) continue;
                long e = Mem.bbE[j] & m;
                ring[j] |= e;
                nRing += Long.bitCount(e);
            }
        }
    }

    /** the tables for the centres of rows lo..hi, up to d columns away */
    static void tables(int lo, int hi, int d) {
        allow(lo, hi, d);
        rings(lo, hi);
        planes(Mem.bbE, lo, hi, false);
        if (nRing > 0) planes(ring, rLo, rHi, true);
    }

    /** the best centre of rows lo..hi (of those in the tables) into fv (its worth in enemy tiles), fx, fy */
    static void best(int lo, int hi, long u, int d) {
        int rv = 0, rx = 0, ry = 0;
        if (nRing > 0) {
            fv = 0;
            find(lo > rLo ? lo : rLo, hi < rHi ? hi : rHi, u, d, true);
            if (fv > 0) { rx = fx; ry = fy; rv = count(fx, fy) + fv + (fv == nRing ? 3 : 0); }
        }
        fv = 0;
        find(lo, hi, u, d, false);
        if (rv >= fv && rv > 0) { fv = rv; fx = rx; fy = ry; }
    }

    static MapLocation bareAt;   // a look round from here found nothing worth a walk
    static int bareUntil;

    static boolean bare() { return G.round < bareUntil && G.cheb(G.here, bareAt) < 3; }

    static void setBare() { bareAt = G.here; bareUntil = G.round + 5; }

    /** true if this turn goes to a splash or to the walk to one */
    static boolean work() throws GameActionException {
        RobotController rc = G.rc;
        int hx = G.here.x, hy = G.here.y, H = G.H;
        if (goal != null) {
            int v = count(goal.x, goal.y), d = G.cheb(G.here, goal);
            if (d < goalBest) { goalBest = d; goalR = G.round; }
            if (G.round - goalR > 5 && d > 2) { badX = goal.x; badY = goal.y; badUntil = G.round + 20; goal = null; }
            else if (v < lev - 1 || v == 0) goal = null;
        }
        boolean paint = rc.getPaint() >= 50, ready = paint && rc.isActionReady();
        if (ready && (Mem.nEnemyPaint >= MIN || Mem.nFr > 0 && Mem.nEnemyPaint > 0)) {
            long u = HERE;
            int fm = 0;
            if (rc.isMovementReady()) {
                boolean out = Mem.net > 0 && !Nav.inTowerRange(G.here);
                for (int d = 8; --d >= 0; )
                    if (rc.canMove(G.DIRS[d]) && !(out && Nav.inTowerRange(G.here.add(G.DIRS[d])))) { fm |= 1 << d; u |= STEP[d]; }
            }
            boolean wide = goal == null && !bare() && Clock.getBytecodesLeft() > 8000;   // ne05
            int w = wide ? 5 : 3, lo = hy > w ? hy - w : 0, hi = hy + w < H ? hy + w : H - 1;
            tables(lo, hi, w);
            int l3 = hy > 3 ? hy - 3 : 0, h3 = hy + 3 < H ? hy + 3 : H - 1;
            best(l3, h3, u, 3);
            int v = fv, x = fx, y = fy;
            if (v < GOOD && sec && Clock.getBytecodesLeft() > 7000) {
                loosen(lo, hi);
                best(l3, h3, u, 3);
                if (fv >= MIN && fv >= v + 2) { v = fv; x = fx; y = fy; }
            }
            if (goal != null && v < count(goal.x, goal.y)) {
                // in reach and not offered: one of us has laid a secondary tile next to it since
                int i = goal.x - hx + 3, j = goal.y - hy + 3;
                if (i >= 0 && i < 7 && j >= 0 && j < 7 && (u >>> j * 7 + i & 1) != 0) goal = null;
            }
            if (v < GOOD) {
                if (goal == null && wide) {
                    afar(lo, hi);
                    best(lo, hi, 0, 5);
                    if (fv >= MIN && fv >= v + FAR) aim(fx, fy, fv);
                    else if (v < MIN) setBare();
                }
                if (goal != null && (lev >= v + FAR || v < MIN)) { walk(); return true; }
            }
            if (v >= MIN) {
                shoot(x, y, v, fm);
                if (rc.isMovementReady() && Clock.getBytecodesLeft() > 8000) next();   // ne05
                return true;
            }
        } else if (goal == null && Clock.getBytecodesLeft() > 8000) next();   // ne05
        if (goal != null) { walk(); return true; }
        return false;
    }

    /** a splash at (x, y), after a step if it takes one (fm: the steps allowed) */
    static void shoot(int x, int y, int v, int fm) throws GameActionException {
        int b = (y - G.here.y + 3) * 7 + x - G.here.x + 3;
        if ((HERE >>> b & 1) == 0) {
            int bc = 1 << 30;
            Direction bd = null;
            for (int d = 8; --d >= 0; ) {
                if ((fm >> d & 1) == 0 || (STEP[d] >>> b & 1) == 0) continue;
                int q = Nav.stepCost(G.here.add(G.DIRS[d]));
                if (q < bc) { bc = q; bd = G.DIRS[d]; }
            }
            if (bd != null) Nav.move(bd);
        }
        fire(x, y, v);
    }

    /** the next goal while the splash cools */
    static void next() throws GameActionException {
        if (bare() || !any(8)) return;
        int hy = G.here.y, H = G.H, lo = hy > 7 ? hy - 7 : 0, hi = hy + 7 < H ? hy + 7 : H - 1;
        tables(lo, hi, 7);
        afar(lo, hi);
        best(hy > 4 ? hy - 4 : 0, hy + 4 < H ? hy + 4 : H - 1, 0, 4);
        int v = fv, x = fx, y = fy;
        if (v < GOOD) {
            best(lo, hi, 0, 7);
            if (fv > v) { v = fv; x = fx; y = fy; }
        }
        if (v < GOOD && sec && Clock.getBytecodesLeft() > 6500) {
            loosen(lo, hi);
            afar(lo, hi);
            best(lo, hi, 0, 7);
            if (fv >= v + 2) { v = fv; x = fx; y = fy; }
        }
        if (v >= MIN) { aim(x, y, v); if (G.rc.isMovementReady()) walk(); }
        else setBare();
    }

    static void aim(int x, int y, int v) {
        goal = new MapLocation(x, y);
        lev = count(x, y);
        goalBest = G.cheb(G.here, goal);
        goalR = G.round;
    }

    static void walk() throws GameActionException {
        if (G.here.distanceSquaredTo(goal) > 4) Nav.goTo(goal);
        else Unit.settle(goal, 4);
        G.why(Plan.NAMES[Jobs.job], goal, "to a splash of " + lev);
    }

    static void fire(int x, int y, int v) throws GameActionException {
        if (Clock.getBytecodesLeft() < 250) return;   // ne05
        MapLocation c = new MapLocation(x, y);
        if (!G.rc.canAttack(c)) return;
        G.rc.attack(c, false);
        Jobs.progress();
        Splasher.ftNear = 0;
        goal = null;
        // the scan of the next turn reads them again
        long m = ~(x > 0 ? 7L << x - 1 : 3L);
        for (int j = y > 0 ? y - 1 : 0, z = y + 1 < G.H ? y + 1 : y; j <= z; j++) Mem.bbE[j] &= m;
        G.why(Plan.NAMES[Jobs.job], c, "splash score " + v);
    }

    /** on a refill trip: a good one in reach, if the paint left covers the way. Within 4 steps of the tower only a big one: it cools 5 turns before I can draw paint */
    static void onTrip(MapLocation tower) throws GameActionException {
        RobotController rc = G.rc;
        int paint = rc.getPaint();
        if (tower == null || paint < 55 || !rc.isActionReady() || Mem.nEnemyPaint < MIN || Clock.getBytecodesLeft() < 7500) return;
        int far = G.cheb(G.here, tower), hy = G.here.y, H = G.H;
        if (paint - 50 < home(tower, far)) return;
        long u = HERE;
        int fm = 0;
        if (rc.isMovementReady()) {
            boolean out = Mem.net > 0 && !Nav.inTowerRange(G.here);
            for (int d = 8; --d >= 0; )
                if (rc.canMove(G.DIRS[d]) && !(out && Nav.inTowerRange(G.here.add(G.DIRS[d])))) { fm |= 1 << d; u |= STEP[d]; }
        }
        int lo = hy > 3 ? hy - 3 : 0, hi = hy + 3 < H ? hy + 3 : H - 1;
        tables(lo, hi, 3);
        best(lo, hi, u, 3);
        int v = fv, x = fx, y = fy;
        if (v < GOOD && sec) {
            loosen(lo, hi);
            best(lo, hi, u, 3);
            if (fv >= v + 2) { v = fv; x = fx; y = fy; }
        }
        if (v >= (far < 5 ? BIG : TRIP)) shoot(x, y, v, fm);
    }

    static final int BIG = 7;    // near the tower it goes to

    /** the paint the way to t takes on a straight line, by the ground as I know it: so empty a unit needs nearly two turns a step */
    static int home(MapLocation t, int d) {
        int n = 5 + d / 4, hx = G.here.x, hy = G.here.y, dx = t.x - hx, dy = t.y - hy, w = G.W;
        char[] tl = Mem.tile;
        for (int i = d; --i > 0; ) {
            int c = tl[(hy + dy * i / d) * w + hx + dx * i / d] & 7;
            if (c == Mem.ENEMY) n += 4;
            else if (c == Mem.EMPTY || c == Mem.UNK) n += 2;
        }
        return n;
    }

    static int near;   // turns at the ruin of the job with nothing to splash

    /** the ruin of the job by memory: no enemy paint and no unseen tile left on its 5x5 */
    static boolean cleaned(MapLocation ru) {
        long m = 31L << (ru.x - 2);
        long[] bE = Mem.bbE, bB = Mem.bbBad, bW = Mem.bbWall;
        for (int y = ru.y - 2, z = y + 5; y < z; y++) {
            if (y < 0 || y >= G.H) continue;
            if (((bE[y] | bB[y] & ~bW[y]) & m) != 0) return false;
        }
        return true;
    }
}
