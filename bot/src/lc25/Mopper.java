package lc25;

import battlecode.common.*;

/** Moppers: drain enemy units (mop or swing), clean enemy paint (first where it blocks our patterns),
 *  hand paint to low allies, refill at towers. */
public class Mopper {
    static boolean refilling;
    static MapLocation rt;

    static void turn() throws GameActionException {
        Unit.start("MOP");
        int paint = G.rc.getPaint();
        if (!refilling && paint < 25) {
            rt = Mem.allyTowerFor(40);
            if (rt != null) refilling = true;
        }
        if (refilling && (paint >= 80 || rt == null)) refilling = false;
        if (refilling) {
            G.why("refill", rt, "paint " + paint);
            act();
            if (!Unit.refill(rt)) { rt = Mem.allyTowerFor(40); if (rt == null) refilling = false; }
            Comms.unitSend();
            return;
        }
        act();
        move();
        act();
        Comms.unitSend();
    }

    static boolean act() throws GameActionException {
        if (!G.rc.isActionReady()) return false;
        RobotInfo[] rs = Mem.robots;
        MapLocation h = G.here;
        // swing if it hits 2+ enemy units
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
        // mop an enemy unit next to me (drains 10 paint, gives me 5)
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
        // clean enemy paint next to me, marked tiles first
        MapLocation best = null;
        int bs = -1;
        int w = G.W;
        for (int dx = -1; dx <= 1; dx++) {
            for (int dy = -1; dy <= 1; dy++) {
                int x = h.x + dx, y = h.y + dy;
                if (!Unit.onMap(x, y)) continue;
                int v = Mem.tile[y * w + x];
                if ((v & 7) != Mem.ENEMY) continue;
                int s = ((v >> 3) & 3) != 0 ? 10 : 1;
                if (s > bs) { bs = s; best = new MapLocation(x, y); }
            }
        }
        if (best != null && G.rc.canAttack(best)) {
            G.rc.attack(best);
            int i = best.y * w + best.x;
            Mem.tile[i] = (Mem.tile[i] & ~7) | Mem.EMPTY;
            G.why("clean", best, bs >= 10 ? "pattern tile" : "enemy paint");
            return true;
        }
        // give paint to a low ally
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

    static void move() throws GameActionException {
        if (!G.rc.isMovementReady()) return;
        RobotInfo e = Mem.nearestEnemyUnit;
        MapLocation t;
        String why;
        if (e != null && !Nav.inTowerRange(e.location)) { t = e.location; why = "chase " + G.tname(e.type); }
        else if (Mem.nearestEnemyPaint != null) { t = Mem.nearestEnemyPaint; why = "enemy paint"; }
        else { t = Nav.explore(); why = "explore"; }
        if (G.here.distanceSquaredTo(t) > 1) Nav.goTo(t);
        if (G.task.equals("-") || !G.rc.isActionReady()) G.why("move", t, why);
    }
}
