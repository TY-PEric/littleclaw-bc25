package lc25;

import battlecode.common.*;

/** Splashers: hit enemy towers in reach, otherwise splash where it paints the most (empty tiles, enemy paint in the
 *  middle 3x3), never over our marked pattern tiles; refill at towers. */
public class Splasher {
    static boolean refilling;
    static MapLocation rt;

    static void turn() throws GameActionException {
        Unit.start("SPL");
        int paint = G.rc.getPaint();
        if (!refilling && paint < 60) {
            rt = Mem.allyTowerFor(100);
            if (rt != null) refilling = true;
        }
        if (refilling && (paint >= 250 || rt == null)) refilling = false;
        if (refilling) {
            G.why("refill", rt, "paint " + paint);
            if (!Unit.refill(rt)) { rt = Mem.allyTowerFor(100); if (rt == null) refilling = false; }
            Comms.unitSend();
            return;
        }
        boolean did = splash(7);
        move();
        if (!did) splash(7);
        Comms.unitSend();
    }

    static int lastScore;

    static boolean splash(int minScore) throws GameActionException {
        if (!G.rc.isActionReady() || G.rc.getPaint() < 50) return false;
        MapLocation h = G.here;
        int w = G.W, hh = G.H;
        int[] t = Mem.tile;
        MapLocation best = null;
        int bs = minScore - 1;
        for (int cx = -2; cx <= 2; cx++) {
            for (int cy = -2; cy <= 2; cy++) {
                if (cx * cx + cy * cy > 4) continue;
                int x0 = h.x + cx, y0 = h.y + cy;
                if (x0 < 0 || y0 < 0 || x0 >= w || y0 >= hh) continue;
                int s = 0;
                for (int dx = -2; dx <= 2; dx++) {
                    int x = x0 + dx;
                    if (x < 0 || x >= w) continue;
                    for (int dy = -2; dy <= 2; dy++) {
                        int d = dx * dx + dy * dy;
                        if (d > 4) continue;
                        int y = y0 + dy;
                        if (y < 0 || y >= hh) continue;
                        int v = t[y * w + x];
                        int code = v & 7;
                        if (((v >> 3) & 3) != 0 && code != Mem.ENEMY) { s -= 3; continue; }
                        if (code == Mem.EMPTY) s += 1;
                        else if (code == Mem.ENEMY && d <= 2) s += 3;
                        else if (code == Mem.RUIN) {
                            int sl = v >> 5;
                            if (sl > 0 && Mem.owner[sl - 1] == 2) s += 25;
                        }
                    }
                }
                if (s > bs) { bs = s; best = new MapLocation(x0, y0); }
            }
        }
        if (best != null && G.rc.canAttack(best)) {
            G.rc.attack(best, false);
            lastScore = bs;
            G.why("splash", best, "score " + bs);
            return true;
        }
        return false;
    }

    static void move() throws GameActionException {
        if (!G.rc.isMovementReady()) return;
        RobotInfo et = Mem.nearestEnemyTower;
        MapLocation t;
        String why;
        if (et != null && G.rc.getHealth() > 90 && Mem.typeCode(et.type) != 2) {
            // get within splash reach of the tower (center r2<=4 from me, tower r2<=4 from center) and stand off after
            t = et.location;
            why = "enemy tower";
            Nav.avoidTowers = !G.rc.isActionReady();
            if (G.here.distanceSquaredTo(t) > 8 || !G.rc.isActionReady()) Nav.goTo(t);
            Nav.avoidTowers = true;
            G.why("move", t, why);
            return;
        }
        if (Mem.nearestEnemyPaint != null) { t = Mem.nearestEnemyPaint; why = "enemy paint"; }
        else if (Mem.nearestEmpty != null) { t = Mem.nearestEmpty; why = "empty"; }
        else { t = Nav.explore(); why = "explore"; }
        Nav.goTo(t);
        if (!G.rc.isActionReady()) G.why("move", t, why);
    }
}
