package lc25;

import battlecode.common.*;

/** Fighting and painting choices for one turn: tower fire, hitting a tower, mop/swing, splash spot, which tile
 *  to paint. Targets come from Jobs; this layer only decides how to act on them. */
public class Micro {
    // ---------------- towers ----------------
    static void towerShoot() throws GameActionException {
        RobotInfo[] rs = Mem.robots;
        RobotInfo best = null;
        int bs = 1 << 30;
        boolean any = false;
        for (int k = rs.length; --k >= 0; ) {
            RobotInfo r = rs[k];
            if (r.team == G.me) continue;
            if (!G.rc.canAttack(r.location)) continue;
            any = true;
            int s = r.health * 4 + (r.type == UnitType.MOPPER ? 200 : 0);
            if (s < bs) { bs = s; best = r; }
        }
        if (best != null && G.rc.canAttack(best.location)) G.rc.attack(best.location);   // ne01
        if (any && G.rc.canAttack(null)) G.rc.attack(null);
    }

    // ---------------- soldier on a tower: hit when ready, stand out of range while reloading ----------------
    static void soldierHitTower(MapLocation t) throws GameActionException {
        int d = G.here.distanceSquaredTo(t);
        if (G.rc.isActionReady() && G.rc.getPaint() >= 5) {
            if (d > 9 && G.rc.isMovementReady()) {
                Direction best = null;
                int bd = d;
                for (Direction c : G.DIRS) {
                    if (!G.rc.canMove(c)) continue;
                    int nd = G.here.add(c).distanceSquaredTo(t);
                    if (nd < bd) { bd = nd; best = c; }
                }
                // lc25be: a step into range, else walk closer with the pathing (it stops at the edge of the tower's
                // range, so a later turn's step goes in and hits). Before, a ready soldier at r2 10-25 with no step
                // into range neither moved nor called the pathing: on MoneyTower 8 soldiers stood 100-250 rounds
                // behind a wall at r2 16 from the tower they were sent to hit
                if (best != null && bd <= 9) Nav.move(best);
                else Nav.goTo(t);
            }
            if (G.rc.canAttack(t)) {
                G.rc.attack(t);
                Jobs.progress();
                G.why("attack", t, "hit");
            } else G.why("attack", t, "approach");
            if (G.here.distanceSquaredTo(t) <= 9 && G.rc.isMovementReady()) Nav.away(t);
        } else {
            if (d <= 9) Nav.away(t);
            else if (d > 25) Nav.goTo(t);
            G.why("attack", t, "reloading out of range");
        }
    }

    // ---------------- splasher on a tower: the splash reaches r2 16, paint and money towers shoot r2 9 ----------------
    static MapLocation splashCenterFor(MapLocation from, MapLocation t) {
        int dx = t.x - from.x, dy = t.y - from.y;
        if (dx * dx + dy * dy > 16) return null;
        for (int cx = -2; cx <= 2; cx++) {
            for (int cy = -2; cy <= 2; cy++) {
                if (cx * cx + cy * cy > 4) continue;
                int ex = dx - cx, ey = dy - cy;
                if (ex * ex + ey * ey > 4) continue;
                int x = from.x + cx, y = from.y + cy;
                if (x < 0 || y < 0 || x >= G.W || y >= G.H) continue;
                return new MapLocation(x, y);
            }
        }
        return null;
    }

    static int towerRange(MapLocation t) {
        int s = Mem.slotAt(t);
        return s >= 0 && Mem.ttype[s] == 2 ? 16 : 9;
    }

    static void splasherHitTower(MapLocation t) throws GameActionException {
        int range = towerRange(t);
        boolean ready = G.rc.isActionReady() && G.rc.getPaint() >= 50;
        if (ready) {
            MapLocation c = splashCenterFor(G.here, t);
            if (c == null && G.rc.isMovementReady()) {
                Direction best = null;
                int bs = 1 << 30;
                for (Direction dir : G.DIRS) {
                    if (!G.rc.canMove(dir)) continue;
                    MapLocation n = G.here.add(dir);
                    if (splashCenterFor(n, t) == null) continue;
                    int s = (n.distanceSquaredTo(t) <= range ? 100 : 0) + Nav.stepCost(n);
                    if (s < bs) { bs = s; best = dir; }
                }
                if (best != null) Nav.move(best);
                else Nav.goTo(t);
                c = splashCenterFor(G.here, t);
            }
            if (c != null && G.rc.canAttack(c)) {
                G.rc.attack(c, false);
                Jobs.progress();
                G.why("attack", t, "splash hit");
            } else G.why("attack", t, "approach");
            if (G.here.distanceSquaredTo(t) <= range && G.rc.isMovementReady()) Nav.away(t);
        } else {
            if (G.here.distanceSquaredTo(t) <= range) Nav.away(t);
            else if (G.here.distanceSquaredTo(t) > 25) Nav.goTo(t);
            G.why("attack", t, "reloading out of range");
        }
    }

    /** v1.3: splash the enemy paint off a ruin's 5x5 (the center with the most enemy tiles of the 5x5 within r2 2);
     *  when memory shows none left, clear the ruin's flag */
    // enemy tiles of the ruin square found this turn (absolute x, y)
    static int[] enX = new int[24], enY = new int[24];

    /** clean enemy paint off a ruin's 5x5: walk to the nearest enemy tile, splash the attackable center that
     *  covers the most of them. v1.2: scores centers from the enemy tiles (no MapLocation or cheb in the inner
     *  loop); lc25f spent about 9,800 bytecodes here and overran on big maps. */
    static void splasherCleanRuin(MapLocation ru) throws GameActionException {
        int w = G.W, hh = G.H;
        char[] t = Mem.tile;
        int ne = 0, unknown = 0;
        int hx = G.here.x, hy = G.here.y;
        int nx = 0, ny = 0, nd = 1 << 30;
        int x0 = ru.x - 2, x1 = ru.x + 2, y0 = ru.y - 2, y1 = ru.y + 2;
        if (x0 < 0) x0 = 0;
        if (y0 < 0) y0 = 0;
        if (x1 >= w) x1 = w - 1;
        if (y1 >= hh) y1 = hh - 1;
        for (int x = x0; x <= x1; x++) {
            int dx = x - hx;
            for (int y = y0; y <= y1; y++) {
                int c = t[y * w + x] & 7;
                if (c == Mem.UNK) {
                    if (x != ru.x || y != ru.y) unknown++;
                } else if (c == Mem.ENEMY) {
                    enX[ne] = x; enY[ne] = y; ne++;
                    int dy = y - hy;
                    int d = dx * dx + dy * dy;
                    if (d < nd) { nd = d; nx = x; ny = y; }
                }
            }
        }
        if (ne == 0 && unknown == 0) {
            Mem.setDirty(Mem.slotAt(ru), 0, G.round);
            Jobs.set(Plan.EXPLORE, null, "ruin cleaned");
            return;
        }
        MapLocation go = ne > 0 ? new MapLocation(nx, ny) : ru;
        if (G.here.distanceSquaredTo(go) > 4) Nav.goTo(go);
        else if (!G.rc.isActionReady() && ne > 0) Unit.settle(go, 4);   // lc25cb: cooling at the ruin: the side with fewer allies
        if (ne > 0 && G.rc.isActionReady() && G.rc.getPaint() >= 50) {
            int mx = G.here.x, my = G.here.y;
            int[] sc = new int[25];   // centers at (mx + i - 2, my + j - 2), index i * 5 + j
            for (int k = 0; k < ne; k++) {
                int ax = enX[k] - mx, ay = enY[k] - my;
                int ia = ax - 1 < -2 ? -2 : ax - 1, ib = ax + 1 > 2 ? 2 : ax + 1;
                int ja = ay - 1 < -2 ? -2 : ay - 1, jb = ay + 1 > 2 ? 2 : ay + 1;
                for (int i = ia; i <= ib; i++) {
                    for (int j = ja; j <= jb; j++) {
                        if (i * i + j * j <= 4) sc[(i + 2) * 5 + j + 2]++;
                    }
                }
            }
            int bs = 0;
            MapLocation best = null;
            for (int k = 0; k < 25; k++) {
                int v = sc[k];
                if (v <= bs) continue;
                MapLocation c = new MapLocation(mx + k / 5 - 2, my + k % 5 - 2);
                if (!G.rc.canAttack(c)) continue;
                bs = v; best = c;
            }
            if (best != null && Clock.getBytecodesLeft() >= 250 && G.rc.canAttack(best)) {   // lc25
                G.rc.attack(best, false);
                Jobs.progress();
                G.why("clean", ru, "splashed " + bs + " enemy tiles");
                return;
            }
        }
        G.why("clean", ru, ne > 0 ? "enemy paint on ruin" : "going to look");
    }

    // ---------------- lc25ca: where to splash next ----------------
    // A splash comes every 5 turns (action cooldown 50) and the move cooldown is 10: a splasher can walk 4 tiles between
    // two splashes. lc25bk walked to the nearest single empty or enemy tile, stopped within r2 2 of it and, when the
    // tiles around it did not reach splash(7), stood there: 37% of its turns doing nothing (the champion's 2%), 164
    // tiles a game in rounds 1-300 against the champion's 352.
    static final int[] POP3 = {0, 1, 1, 2, 1, 2, 2, 3};
    // candidate centers: a 2-tile lattice within vision (r2 20), and the steps past 2 it takes to get one in reach
    static final int[] GDX = {0, 2, -2, 0, 0, 2, 2, -2, -2, 4, -4, 0, 0, 4, 4, -4, -4, 2, 2, -2, -2};
    static final int[] GDY = {0, 0, 0, 2, -2, 2, -2, 2, -2, 0, 0, 4, -4, 2, -2, 2, -2, 4, -4, 4, -4};
    static final int[] GPEN = {0, 0, 0, 0, 0, 0, 0, 0, 0, 2, 2, 2, 2, 2, 2, 2, 2, 2, 2, 2, 2};
    static long[] gE = new long[13], gM = new long[13], gS = new long[13], kp = new long[13];
    static MapLocation goal;

    /** lc25el: the tiles of rows hy - 6 .. hy + 6 that soldiers of ours are painting a pattern on: the 5x5 of started free
     *  ruins in sight and of our resource patterns. A splash is all primary, so it does not help there and is not scored */
    static void keepRows() {
        long[] K = kp, bk = Mem.bbK;
        for (int i = 13; --i >= 0; ) K[i] = 0;
        int y0 = G.here.y - 6, a = y0 - 2 < 0 ? 0 : y0 - 2, b = y0 + 14 < G.H ? y0 + 14 : G.H - 1;
        for (int y = a; y <= b; y++) {
            long r = bk[y];
            if (r != 0) keep5(r | r << 1 | r >>> 1 | r << 2 | r >>> 2, y - y0);
        }
        for (int k = Mem.nFr; --k >= 0; ) {
            int s = Mem.frS[k];
            if (Mem.stN[s] > 0 && Mem.owner[s] == 0) keep5(31L << (Mem.ruin[s].x - 2), Mem.ruin[s].y - y0);
        }
    }

    static void keep5(long r, int i) {
        for (int j = i > 2 ? i - 2 : 0, e = i < 10 ? i + 2 : 12; j <= e; j++) kp[j] |= r;
    }

    /** rows hy - 6 .. hy + 6 of enemy paint, empty tiles that count and our secondary paint, each shifted left by one: bits
     *  x-1, x, x+1 of a row are (v >>> x) & 7 */
    static void splashRows() {
        keepRows();
        int hy = G.here.y, H = G.H;
        long full = (1L << G.W) - 1;
        long[] bE = Mem.bbE, bB = Mem.bbBad, bP = Mem.bbP, bS = Mem.bbS, E = gE, M = gM, S = gS, K = kp;
        for (int i = 13; --i >= 0; ) {
            int y = hy - 6 + i;
            if (y < 0 || y >= H) { E[i] = 0; M[i] = 0; S[i] = 0; continue; }
            E[i] = bE[y] << 1;
            M[i] = (~(bB[y] | bP[y] | bS[y] | K[i]) & full) << 1;
            S[i] = bS[y] << 1;
        }
    }

    /** the score of a splash at (x, y), row i of the rows above: enemy paint within r2 2 3 each (only there is it
     *  overwritten), empty tiles within r2 4 1 each; -1000 with our secondary paint in reach (v1.9: a splash is all
     *  primary; never break a ring or pattern) */
    static int splashAt(int x, int i) {
        long[] E = gE, M = gM, S = gS;
        long s0 = S[i], m0 = M[i];
        if ((((S[i - 1] | s0 | S[i + 1]) >>> x) & 7 | ((S[i - 2] | S[i + 2]) >>> (x + 1)) & 1 | ((s0 << 1) >>> x) & 1 | (s0 >>> (x + 3)) & 1) != 0)
            return -1000;
        int[] P = POP3;
        return 3 * (P[(int) (E[i - 1] >>> x) & 7] + P[(int) (E[i] >>> x) & 7] + P[(int) (E[i + 1] >>> x) & 7])
                + P[(int) (M[i - 1] >>> x) & 7] + P[(int) (m0 >>> x) & 7] + P[(int) (M[i + 1] >>> x) & 7]
                + ((int) (M[i - 2] >>> (x + 1)) & 1) + ((int) (M[i + 2] >>> (x + 1)) & 1)
                + ((int) ((m0 << 1) >>> x) & 1) + ((int) (m0 >>> (x + 3)) & 1);
    }

    /** the lattice point in sight where a splash scores most by memory (enemy paint within r2 2 of the center: 3, an
     *  empty tile within r2 4: 1), less a point per step past 2 to get it in reach; not one with our secondary paint
     *  in reach (a pattern) or in a known enemy tower's range. Sets and returns goal, null if none reaches minScore.
     *  Row bitboards of Mem, about 3000 bytecodes. */
    static MapLocation splashGoal(int minScore) {
        splashRows();
        int hx = G.here.x, hy = G.here.y, W = G.W, H = G.H, bs = minScore - 1;
        MapLocation best = null;
        for (int k = 21; --k >= 0; ) {
            int x = hx + GDX[k], y = hy + GDY[k];
            if (x < 0 || y < 0 || x >= W || y >= H) continue;
            int v = splashAt(x, y - hy + 6) - GPEN[k];
            if (v <= bs) continue;
            MapLocation c = new MapLocation(x, y);
            if (Mem.net > 0 && Nav.inTowerRange(c)) continue;
            bs = v;
            best = c;
        }
        goal = best;
        return best;
    }

    static final int[] SDX = {2, -2, 0, 0, 1, 1, -1, -1, 1, -1, 0, 0, 0}, SDY = {0, 0, 2, -2, 1, -1, 1, -1, 0, 0, 1, -1, 0};

    // ---------------- splash where it paints the most ----------------
    /** splash the best center in reach (r2 4) by splashAt, an enemy tower within r2 4 of it 25 more */
    static boolean splash(int minScore) throws GameActionException {
        if (!G.rc.isActionReady() || G.rc.getPaint() < 50) return false;
        splashRows();
        int hx = G.here.x, hy = G.here.y, W = G.W, H = G.H, bs = minScore - 1, bx = 0, by = 0;
        for (int k = 13; --k >= 0; ) {
            int x = hx + SDX[k], y = hy + SDY[k];
            if (x < 0 || y < 0 || x >= W || y >= H) continue;
            int v = splashAt(x, y - hy + 6);
            if (v < 0) continue;
            for (int e = Mem.net; --e >= 0; ) {
                int ex = Mem.et[e].x - x, ey = Mem.et[e].y - y;
                if (ex * ex + ey * ey <= 4) v += 25;
            }
            if (v > bs) { bs = v; bx = x; by = y; }
        }
        if (bs < minScore) return false;
        MapLocation best = new MapLocation(bx, by);
        if (!G.rc.canAttack(best)) return false;
        G.rc.attack(best, false);
        G.why(Plan.NAMES[Jobs.job], best, "splash score " + bs);
        return true;
    }

    // ---------------- mopper ----------------
    /** swing if it hits 2+ enemies, else drain an adjacent enemy, else clean adjacent enemy paint (tiles in the
     *  5x5 around focus first, then those of patterns being painted), else give paint to a low ally */
    static boolean mop(MapLocation focus) throws GameActionException {
        if (!G.rc.isActionReady() || Clock.getBytecodesLeft() < 2000) return false;   // lc25
        RobotInfo[] rs = Mem.robots;
        MapLocation h = G.here;
        Direction bestDir = null;
        int bestHits = 1;
        for (Direction d : G.CARD) {
            int hits = 0;
            for (int k = rs.length; --k >= 0; ) {
                RobotInfo r = rs[k];
                if (r.team == G.me || r.type.isTowerType()) continue;
                if (inSwing(h, d, r.location)) hits++;
            }
            if (hits > bestHits) { bestHits = hits; bestDir = d; }
        }
        if (bestDir != null && Clock.getBytecodesLeft() >= 250 && G.rc.canMopSwing(bestDir)) {   // lc25
            G.rc.mopSwing(bestDir);
            G.why("swing", h.add(bestDir), bestHits + " enemies");
            return true;
        }
        RobotInfo tgt = null;
        int bp = -1;
        for (int k = rs.length; --k >= 0; ) {
            RobotInfo r = rs[k];
            if (r.team == G.me || r.type.isTowerType()) continue;
            if (h.distanceSquaredTo(r.location) > 2) continue;
            int p = r.paintAmount + (r.type == UnitType.SOLDIER ? 30 : 0);
            if (p > bp && G.rc.canAttack(r.location)) { bp = p; tgt = r; }
        }
        if (tgt != null && Clock.getBytecodesLeft() >= 250 && G.rc.canAttack(tgt.location)) {   // lc25
            G.rc.attack(tgt.location);
            G.why("mop unit", tgt.location, G.tname(tgt.type));
            return true;
        }
        MapLocation best = null;
        int bs = -1;
        int w = G.W;
        boolean kept = false;
        for (int dx = -1; dx <= 1; dx++) {
            for (int dy = -1; dy <= 1; dy++) {
                int x = h.x + dx, y = h.y + dy;
                if (!Unit.onMap(x, y)) continue;
                int v = Mem.tile[y * w + x];
                if ((v & 7) != Mem.ENEMY) continue;
                int s = 1;
                if (focus != null && Math.abs(x - focus.x) <= 2 && Math.abs(y - focus.y) <= 2) s = 20;
                else {   // lc25el: a pattern of ours is being painted there (keepRows)
                    if (!kept) { kept = true; keepRows(); }
                    if (((kp[dy + 6] >>> x) & 1) != 0) s = 10;
                }
                if (s > bs) { bs = s; best = new MapLocation(x, y); }
            }
        }
        if (best != null && Clock.getBytecodesLeft() >= 250 && G.rc.canAttack(best)) {   // lc25
            G.rc.attack(best);
            Mem.setCode(best, Mem.EMPTY);
            Jobs.progress();
            G.why("clean", best, bs >= 20 ? "ruin tile" : (bs >= 10 ? "pattern tile" : "enemy paint"));
            return true;
        }
        int mine = G.rc.getPaint();
        if (mine >= 60) {
            RobotInfo low = null;
            int lp = 1 << 30;
            for (int k = rs.length; --k >= 0; ) {
                RobotInfo r = rs[k];
                if (r.team != G.me || r.type.isTowerType() || r.type == UnitType.MOPPER) continue;
                if (h.distanceSquaredTo(r.location) > 2) continue;
                int frac = r.paintAmount * 100 / r.type.paintCapacity;
                if (frac < 40 && frac < lp) { lp = frac; low = r; }
            }
            if (low != null) {
                int amt = Math.min(mine - 40, low.type.paintCapacity - low.paintAmount);
                if (amt > 0 && Clock.getBytecodesLeft() >= 250 && G.rc.canTransferPaint(low.location, amt)) {   // lc25
                    G.rc.transferPaint(low.location, amt);
                    G.why("give paint", low.location, amt + "");
                    return true;
                }
            }
        }
        return false;
    }

    /** the six tiles hit by a swing toward d (matches the engine's table) */
    static boolean inSwing(MapLocation h, Direction d, MapLocation l) {
        int dx = l.x - h.x, dy = l.y - h.y;
        switch (d) {
            case NORTH: return (dy == 1 || dy == 2) && dx >= -1 && dx <= 1;
            case SOUTH: return (dy == -1 || dy == -2) && dx >= -1 && dx <= 1;
            case EAST: return (dx == 1 || dx == 2) && dy >= -1 && dy <= 1;
            default: return (dx == -1 || dx == -2) && dy >= -1 && dy <= 1;
        }
    }

    // ---------------- soldier painting ----------------
    static final int[] REACH7 = {8, 62, 62, 127, 62, 62, 8};   // rows -3 .. 3 of the disc r2 9, bit dx + 3

    /** lc25el: paint one tile in passing, by the bit rows and without marks: what a free ruin in reach still needs (its type
     *  as our paint there says, else the one to come next; a single tile already keeps the enemy from finishing it without
     *  a mopper), then what a resource pattern begun by one of ours needs, then plain ground if it may (Plan.groundOk) */
    static void paintAny() throws GameActionException {
        if (!G.rc.isActionReady() || G.rc.getPaint() < 25 || Clock.getBytecodesLeft() < 2000) return;   // lc25
        int hx = G.here.x, hy = G.here.y, sh = hx - 5, W = G.W, H = G.H;
        int y0 = hy > 5 ? hy - 5 : 0, y1 = hy + 5 < H ? hy + 5 : H - 1;
        long[] bR = Mem.bbR, bK = Mem.bbK, bC = Mem.bbC;
        int bd = 99, bx = 0, by = 0, bt = 0, bq = 0;
        for (int y = y0; y <= y1; y++) {
            long r = bR[y];
            if (r == 0) continue;
            for (int m = (int) (sh >= 0 ? r >>> sh : r << -sh) & 2047; m != 0; m &= m - 1) {
                int x = sh + Integer.numberOfTrailingZeros(m), s = (Mem.tile[y * W + x] >> 5) - 1;
                if (s < 0 || Mem.owner[s] != 0 || x < 2 || y < 2 || x + 2 >= W || y + 2 >= H) continue;
                int dx = x > hx ? x - hx : hx - x, dy = y > hy ? y - hy : hy - y, d = dx > dy ? dx : dy;
                if (d >= bd) continue;
                int t = Pat.typeOf(s);
                Pat.look(x, y, Pat.OF[t], Pat.RING);
                int q = Pat.wrong & Pat.disc(Pat.HW9, 3, x - hx, y - hy);
                if (q == 0) continue;
                q &= ~Pat.held(x, y, Pat.OF[t]);   // lc25em: the tiles of a finished pattern are the builder's, last
                if (q == 0) continue;
                if (Mem.stT[s] < 0 && (q & Pat.ONLY[t]) != 0) q &= Pat.ONLY[t];   // the first tile tells the type
                bd = d; bx = x; by = y; bt = t; bq = q;
            }
        }
        if (bd < 99) {
            Pat.sec = Pat.OF[bt];
            if (Soldier.dab(bx, by, Pat.nearest(bq, hx - bx, hy - by))) return;
        }
        // lc25eo: the four tiles next to a tower of ours (the first colour in every pattern): a unit on our paint that is joined to a tower
        // hears it and is heard. The starting towers stand on bare ground: 59% of our units born in rounds 6-30 and 38% in
        // rounds 61-100 heard nothing of the ruins their tower knew
        RobotInfo[] rs = Mem.robots;
        for (int k = rs.length; --k >= 0; ) {
            RobotInfo o = rs[k];
            if (o.team != G.me || !o.type.isTowerType()) continue;
            int tx = o.location.x, ty = o.location.y;
            if ((tx - hx) * (tx - hx) + (ty - hy) * (ty - hy) > 16) continue;
            for (int q = 8; (q -= 2) >= 0; ) {
                int x = tx + Nav.DX[q], y = ty + Nav.DY[q];
                if ((x - hx) * (x - hx) + (y - hy) * (y - hy) > 9 || x < 0 || y < 0 || x >= W || y >= H || (Mem.tile[y * W + x] & 7) != Mem.EMPTY) continue;
                MapLocation c = new MapLocation(x, y);
                if (!G.rc.canAttack(c)) continue;
                G.rc.attack(c, false);
                Mem.setCode(x, y, Mem.ALLY_P);
                return;
            }
        }
        for (int y = y0; y <= y1; y++) {
            long r = bK[y] & ~bC[y];
            if (r == 0) continue;
            for (int m = (int) (sh >= 0 ? r >>> sh : r << -sh) & 2047; m != 0; m &= m - 1) {
                int x = sh + Integer.numberOfTrailingZeros(m);
                if (x < 2 || y < 2 || x + 2 >= W || y + 2 >= H) continue;
                Pat.look(x, y, Pat.SRP, Pat.FULL);
                // only its empty tiles: from here I may not see the finished pattern that wants the others as they are
                int q = Pat.en != 0 ? 0 : Pat.wrong & Pat.disc(Pat.HW9, 3, x - hx, y - hy) & ~(Pat.win(Mem.bbS, x - 2, y) | Pat.win(Mem.bbP, x - 2, y));
                // lc25em: not one that disagrees with an active pattern or one further along (Pat.held)
                if (q != 0 && !Pat.clash(x, y, 25 - Integer.bitCount(Pat.wrong | Pat.unk)) && Soldier.dab(x, y, Pat.nearest(q, hx - x, hy - y))) return;
            }
        }
        int paint = G.rc.getPaint();   // ne01
        if (Plan.lean() ? !Plan.leanGroundOk(paint) : !Plan.groundOk(paint)) return;
        long full = W >= 64 ? -1L : (1L << W) - 1;
        long[] bB = Mem.bbBad, bP = Mem.bbP, bS = Mem.bbS;
        sh = hx - 3;
        bd = 99;
        for (int y = hy > 3 ? hy - 3 : 0, y2 = hy + 3 < H ? hy + 3 : H - 1; y <= y2; y++) {
            long r = ~(bB[y] | bP[y] | bS[y]) & full;
            int m = (int) (sh >= 0 ? r >>> sh : r << -sh) & REACH7[y - hy + 3];
            if (m == 0) continue;
            int a = Integer.numberOfTrailingZeros(m >>> 3), l = Integer.numberOfLeadingZeros(m & 7) - 28;   // steps right, left
            if ((m & 7) == 0 || a < l) l = -a;
            int d = l * l + (y - hy) * (y - hy);
            if (d < bd) { bd = d; bx = hx - l; by = y; }
        }
        if (bd == 99) return;
        MapLocation c = new MapLocation(bx, by);
        if (Clock.getBytecodesLeft() < 250 || !G.rc.canAttack(c)) return;   // lc25
        boolean sec = ground(bx, by);
        G.rc.attack(c, sec);
        Mem.setCode(bx, by, sec ? Mem.ALLY_S : Mem.ALLY_P);
    }

    /** the colour of plain ground: in the 5x5 of our own tower that tower's, else the 4-grid resource pattern's (v1.13) */
    static boolean ground(int x, int y) {
        int sh = x - 2, y1 = y + 2 < G.H ? y + 2 : G.H - 1;
        for (int yy = y > 2 ? y - 2 : 0; yy <= y1; yy++) {
            long r = Mem.bbR[yy];
            if (r == 0) continue;
            int m = (int) (sh >= 0 ? r >>> sh : r << -sh) & 31;
            if (m == 0) continue;
            int rx = sh + Integer.numberOfTrailingZeros(m), s = (Mem.tile[yy * G.W + rx] >> 5) - 1;
            if (s < 0 || Mem.owner[s] == 2) break;
            int t = Mem.owner[s] == 1 ? Mem.ttype[s] : Pat.typeOf(s);
            return ((Pat.OF[t] >> ((y - yy + 2) * 5 + x - rx + 2)) & 1) != 0;
        }
        return ((Mem.LAT >> (((x + 2) & 3) * 4 + ((y + 2) & 3))) & 1) != 0;
    }
}
