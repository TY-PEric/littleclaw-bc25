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
        if (best != null) G.rc.attack(best.location);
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
            if (best != null) {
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
    static long[] gE = new long[13], gM = new long[13], gS = new long[13];
    static MapLocation goal;

    /** the lattice point in sight where a splash scores most by memory (enemy paint within r2 2 of the center: 3, an
     *  empty tile within r2 4: 1), less a point per step past 2 to get it in reach; not one with our secondary paint
     *  in reach (a pattern) or in a known enemy tower's range. Sets and returns goal, null if none reaches minScore.
     *  Row bitboards of Mem, about 2500 bytecodes. */
    static MapLocation splashGoal(int minScore) {
        int hx = G.here.x, hy = G.here.y, W = G.W, H = G.H;
        long full = (1L << W) - 1;
        long[] bE = Mem.bbE, bB = Mem.bbBad, bP = Mem.bbP, bS = Mem.bbS, E = gE, M = gM, S = gS;
        for (int i = 13; --i >= 0; ) {
            int y = hy - 6 + i;
            if (y < 0 || y >= H) { E[i] = 0; M[i] = 0; S[i] = 0; continue; }
            E[i] = bE[y] << 1;
            M[i] = (~(bB[y] | bP[y] | bS[y]) & full) << 1;
            S[i] = bS[y] << 1;
        }
        // E, M, S hold each row shifted left by one: bits x-1, x, x+1 of a row are (v >>> x) & 7
        int[] P = POP3;
        MapLocation best = null;
        int bs = minScore - 1;
        for (int k = 21; --k >= 0; ) {
            int x = hx + GDX[k], y = hy + GDY[k];
            if (x < 0 || y < 0 || x >= W || y >= H) continue;
            int i = y - hy + 6;
            long m0 = M[i];
            int v = 3 * (P[(int) ((E[i - 1] >>> x) & 7)] + P[(int) ((E[i] >>> x) & 7)] + P[(int) ((E[i + 1] >>> x) & 7)])
                    + P[(int) ((M[i - 1] >>> x) & 7)] + P[(int) ((m0 >>> x) & 7)] + P[(int) ((M[i + 1] >>> x) & 7)]
                    + (int) ((M[i - 2] >>> (x + 1)) & 1) + (int) ((M[i + 2] >>> (x + 1)) & 1)
                    + (int) (((m0 << 1) >>> x) & 1) + (int) ((m0 >>> (x + 3)) & 1) - GPEN[k];
            if (v <= bs) continue;
            if ((((S[i - 1] | S[i] | S[i + 1]) >>> x) & 7) != 0 || (((S[i - 2] | S[i + 2]) >>> (x + 1)) & 1) != 0
                    || (((S[i] << 1) >>> x) & 1) != 0 || ((S[i] >>> (x + 3)) & 1) != 0) continue;
            // lc25cb: the bit count is an upper bound; score the 13 tiles the way splash() will (our marked tiles -3:
            // a tower pattern being painted drew lc25ca splashers that then would not splash there)
            v = exactScore(x, y) - GPEN[k];
            if (v <= bs) continue;
            MapLocation c = new MapLocation(x, y);
            if (Mem.net > 0 && Nav.inTowerRange(c)) continue;
            bs = v;
            best = c;
        }
        goal = best;
        return best;
    }

    static final int[] SDX = {2, -2, 0, 0, 0, 1, -1, 0, 0, 1, 1, -1, -1};
    static final int[] SDY = {0, 0, 2, -2, 0, 0, 0, 1, -1, 1, -1, 1, -1};

    /** lc25cb: splash()'s score of a center from memory (no enemy tower bonus: goals stay out of tower range) */
    static int exactScore(int x, int y) {
        char[] t = Mem.tile;
        int W = G.W, H = G.H, s = 0;
        for (int k = 13; --k >= 0; ) {
            int px = x + SDX[k], py = y + SDY[k];
            if (px < 0 || py < 0 || px >= W || py >= H) continue;
            int v = t[py * W + px], code = v & 7;
            if (code == Mem.ALLY_S) return -1000;
            if (((v >> 3) & 3) != 0 && code != Mem.ENEMY) s -= 3;
            else if (code == Mem.EMPTY) s++;
            else if (code == Mem.ENEMY && k >= 4) s += 3;
        }
        return s;
    }

    // ---------------- splash where it paints the most ----------------
    static int[] vNear = new int[81], vFar = new int[81];

    /** score each reachable center: empty +1, enemy paint +3 if within r2 2 of the center (only there is it
     *  overwritten), enemy tower +25, our marked tile -3. Values are filled once into 9x9 grids around me. */
    static boolean splash(int minScore) throws GameActionException {
        if (!G.rc.isActionReady() || G.rc.getPaint() < 50) return false;
        MapLocation h = G.here;
        int w = G.W, hh = G.H;
        char[] t = Mem.tile;
        int[] vn = vNear, vf = vFar;
        for (int gx = 0; gx < 9; gx++) {
            int x = h.x + gx - 4;
            boolean inX = x >= 0 && x < w;
            for (int gy = 0; gy < 9; gy++) {
                int g = gx * 9 + gy;
                int y = h.y + gy - 4;
                if (!inX || y < 0 || y >= hh) { vn[g] = 0; vf[g] = 0; continue; }
                int v = t[y * w + x];
                int code = v & 7;
                int a, b;
                if (code == Mem.ALLY_S) { a = -1000; b = -1000; }   // v1.9: a splash is all primary; never break a ring or pattern
                else if (((v >> 3) & 3) != 0 && code != Mem.ENEMY) { a = -3; b = -3; }
                else if (code == Mem.EMPTY) { a = 1; b = 1; }
                else if (code == Mem.ENEMY) { a = 3; b = 0; }
                else if (code == Mem.RUIN && (v >> 5) > 0 && Mem.owner[(v >> 5) - 1] == 2) { a = 25; b = 25; }
                else { a = 0; b = 0; }
                vn[g] = a;
                vf[g] = b;
            }
        }
        MapLocation best = null;
        int bs = minScore - 1;
        for (int cx = -2; cx <= 2; cx++) {
            for (int cy = -2; cy <= 2; cy++) {
                if (cx * cx + cy * cy > 4) continue;
                int x0 = h.x + cx, y0 = h.y + cy;
                if (x0 < 0 || y0 < 0 || x0 >= w || y0 >= hh) continue;
                int g = (cx + 4) * 9 + (cy + 4);
                int s = vn[g] + vn[g - 9] + vn[g + 9] + vn[g - 1] + vn[g + 1] + vn[g - 10] + vn[g - 8] + vn[g + 8] + vn[g + 10]
                        + vf[g - 18] + vf[g + 18] + vf[g - 2] + vf[g + 2];
                if (s > bs) { bs = s; best = new MapLocation(x0, y0); }
            }
        }
        if (best != null && G.rc.canAttack(best)) {
            G.rc.attack(best, false);
            G.why(Plan.NAMES[Jobs.job], best, "splash score " + bs);
            return true;
        }
        return false;
    }

    // ---------------- mopper ----------------
    /** swing if it hits 2+ enemies, else drain an adjacent enemy, else clean adjacent enemy paint (tiles in the
     *  5x5 around focus first, then marked tiles), else give paint to a low ally */
    static boolean mop(MapLocation focus) throws GameActionException {
        if (!G.rc.isActionReady()) return false;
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
        if (bestDir != null && G.rc.canMopSwing(bestDir)) {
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
        if (tgt != null) {
            G.rc.attack(tgt.location);
            G.why("mop unit", tgt.location, G.tname(tgt.type));
            return true;
        }
        MapLocation best = null;
        int bs = -1;
        int w = G.W;
        for (int dx = -1; dx <= 1; dx++) {
            for (int dy = -1; dy <= 1; dy++) {
                int x = h.x + dx, y = h.y + dy;
                if (!Unit.onMap(x, y)) continue;
                int v = Mem.tile[y * w + x];
                if ((v & 7) != Mem.ENEMY) continue;
                int s = 1;
                if (focus != null && Math.abs(x - focus.x) <= 2 && Math.abs(y - focus.y) <= 2) s = 20;
                else if (((v >> 3) & 3) != 0) s = 10;
                if (s > bs) { bs = s; best = new MapLocation(x, y); }
            }
        }
        if (best != null && G.rc.canAttack(best)) {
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
                if (amt > 0 && G.rc.canTransferPaint(low.location, amt)) {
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
    /** paint one tile: a marked tile with the wrong color, else the nearest empty unmarked tile (mine first) */
    static void paintAny() throws GameActionException {
        if (!G.rc.isActionReady() || G.rc.getPaint() < 25) return;
        boolean lean = G.type == UnitType.SOLDIER && Plan.lean();   // v1.10 opening: pattern tiles only
        MapLocation h = G.here;
        int w = G.W;
        char[] t = Mem.tile;
        MapLocation best = null;
        boolean bestSec = false;
        int bs = 1 << 30;
        // lc25do contest: the empty tiles of the nearest dirty free ruin's 5x5 (the enemy painted in it) come right
        // after marked ones: our paint there cannot be painted over, so the enemy needs a mopper before it can finish
        MapLocation dz = lean ? null : Mem.knownDirty;
        int zx = -99, zy = -99;
        if (dz != null && G.cheb(h, dz) <= 5) { zx = dz.x; zy = dz.y; }
        for (int dx = -3; dx <= 3; dx++) {
            int x = h.x + dx;
            if (x < 0 || x >= w) continue;
            for (int dy = -3; dy <= 3; dy++) {
                int d = dx * dx + dy * dy;
                if (d > 9) continue;
                int y = h.y + dy;
                if (y < 0 || y >= G.H) continue;
                int v = t[y * w + x];
                int code = v & 7, mk = (v >> 3) & 3;
                int s;
                boolean sec = false;
                if (mk != 0) {
                    int want = mk == 2 ? Mem.ALLY_S : Mem.ALLY_P;
                    if (code == want || code == Mem.ENEMY || code == Mem.UNK) continue;
                    // lc25db: a mark (often an old one in memory) against our paint inside an active pattern of ours:
                    // leave it (lc25da: most patterns our own units broke were repainted here by passing soldiers)
                    if (code != Mem.EMPTY && Soldier.inActiveSrp(x, y)) continue;
                    s = d;
                    sec = mk == 2;
                } else if (code == Mem.EMPTY && !lean) {
                    s = (x - zx <= 2 && zx - x <= 2 && y - zy <= 2 && zy - y <= 2) ? 50 + d : 100 + d;
                    sec = ((Mem.LAT >> (((x + 2) & 3) * 4 + ((y + 2) & 3))) & 1) != 0;   // v1.13: 4-grid pattern colours
                } else continue;
                if (s < bs) { bs = s; best = new MapLocation(x, y); bestSec = sec; }
            }
        }
        if (best != null && bs >= 50) {
            // v1.13b: an empty tile in the 5x5 of a ruin we may build on takes the money tower's colour (most towers are
            // money towers; with the grid colour there, towers 7-8 took 36-39 paint actions instead of 24-26), and one in
            // the 5x5 of our own tower that tower's colour
            int bx = best.x, by = best.y;
            search:
            for (int dx = -2; dx <= 2; dx++) {
                int x = bx + dx;
                if (x < 0 || x >= w) continue;
                for (int dy = -2; dy <= 2; dy++) {
                    int y = by + dy;
                    if (y < 0 || y >= G.H) continue;
                    int v = t[y * w + x];
                    if ((v & 7) != Mem.RUIN) continue;
                    int s = (v >> 5) - 1;
                    if (s < 0) continue;
                    int o = Mem.owner[s], pat;
                    if (o == 0) pat = Plan.expectPat();   // lc25da: the type the next tower will likely take
                    else if (o == 1) { int tt = Mem.ttype[s]; pat = tt == 0 ? Mem.PAT_PAINT : (tt == 1 ? Mem.PAT_MONEY : Mem.PAT_DEF); }
                    else break search;
                    bestSec = ((pat >> ((2 - dx) * 5 + (2 - dy))) & 1) != 0;   // the tile is at (-dx, -dy) from the ruin
                    break search;
                }
            }
        }
        if (best != null && G.rc.canAttack(best)) {
            // lc25db: memory of a tile outside this turn's small scan can be a turn old: look again before painting
            // (lc25da: 4 new patterns had a tile repainted by a soldier that still thought it empty or unmarked)
            if (h.distanceSquaredTo(best) > Mem.scanR2 || Mem.scanRound != G.round) {
                MapInfo mi = G.rc.senseMapInfo(best);
                PaintType p = mi.getPaint();
                if (bs >= 50) { if (p != PaintType.EMPTY) return; }
                else {
                    PaintType m = mi.getMark();
                    if (m == PaintType.EMPTY || m == p || p.isEnemy()) return;
                    bestSec = m == PaintType.ALLY_SECONDARY;
                }
            }
            G.rc.attack(best, bestSec);
            Mem.setCode(best, bestSec ? Mem.ALLY_S : Mem.ALLY_P);
        }
    }
}
