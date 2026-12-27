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
                if (best != null && (bd <= 9 || d > 25)) Nav.move(best);
                else if (best == null || d > 25) Nav.goTo(t);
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
    static void splasherCleanRuin(MapLocation ru) throws GameActionException {
        int w = G.W, hh = G.H;
        int[] t = Mem.tile;
        int enemy = 0, unknown = 0;
        MapLocation near = null;
        int nd = 1 << 30;
        for (int dx = -2; dx <= 2; dx++) {
            int x = ru.x + dx;
            if (x < 0 || x >= w) continue;
            for (int dy = -2; dy <= 2; dy++) {
                int y = ru.y + dy;
                if (y < 0 || y >= hh || (dx == 0 && dy == 0)) continue;
                int c = t[y * w + x] & 7;
                if (c == Mem.UNK) unknown++;
                else if (c == Mem.ENEMY) {
                    enemy++;
                    int d = (x - G.here.x) * (x - G.here.x) + (y - G.here.y) * (y - G.here.y);
                    if (d < nd) { nd = d; near = new MapLocation(x, y); }
                }
            }
        }
        if (enemy == 0 && unknown == 0) {
            Mem.setDirty(Mem.slotAt(ru), 0, G.round);
            Jobs.set(Plan.EXPLORE, null, "ruin cleaned");
            return;
        }
        MapLocation go = near != null ? near : ru;
        if (G.here.distanceSquaredTo(go) > 4) Nav.goTo(go);
        if (near != null && G.rc.isActionReady() && G.rc.getPaint() >= 50) {
            MapLocation best = null;
            int bs = 0;
            for (int dx = -2; dx <= 2; dx++) {
                for (int dy = -2; dy <= 2; dy++) {
                    if (dx * dx + dy * dy > 4) continue;
                    MapLocation c = new MapLocation(G.here.x + dx, G.here.y + dy);
                    if (!G.rc.canAttack(c)) continue;
                    int sc = 0;
                    for (int ex = -1; ex <= 1; ex++) {
                        for (int ey = -1; ey <= 1; ey++) {
                            int x = c.x + ex, y = c.y + ey;
                            if (x < 0 || y < 0 || x >= w || y >= hh) continue;
                            if (G.cheb(ru, new MapLocation(x, y)) <= 2 && (t[y * w + x] & 7) == Mem.ENEMY) sc++;
                        }
                    }
                    if (sc > bs) { bs = sc; best = c; }
                }
            }
            if (best != null) {
                G.rc.attack(best, false);
                Jobs.progress();
                G.why("clean", ru, "splashed " + bs + " enemy tiles");
                return;
            }
        }
        G.why("clean", ru, near != null ? "enemy paint on ruin" : "going to look");
    }

    // ---------------- splash where it paints the most ----------------
    static int[] vNear = new int[81], vFar = new int[81];

    /** score each reachable center: empty +1, enemy paint +3 if within r2 2 of the center (only there is it
     *  overwritten), enemy tower +25, our marked tile -3. Values are filled once into 9x9 grids around me. */
    static boolean splash(int minScore) throws GameActionException {
        if (!G.rc.isActionReady() || G.rc.getPaint() < 50) return false;
        MapLocation h = G.here;
        int w = G.W, hh = G.H;
        int[] t = Mem.tile;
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
                if (((v >> 3) & 3) != 0 && code != Mem.ENEMY) { a = -3; b = -3; }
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
        MapLocation h = G.here;
        int w = G.W;
        int[] t = Mem.tile;
        MapLocation best = null;
        boolean bestSec = false;
        int bs = 1 << 30;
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
                    s = d;
                    sec = mk == 2;
                } else if (code == Mem.EMPTY) {
                    s = 100 + d;
                } else continue;
                if (s < bs) { bs = s; best = new MapLocation(x, y); bestSec = sec; }
            }
        }
        if (best != null && G.rc.canAttack(best)) {
            G.rc.attack(best, bestSec);
            Mem.setCode(best, bestSec ? Mem.ALLY_S : Mem.ALLY_P);
        }
    }
}
