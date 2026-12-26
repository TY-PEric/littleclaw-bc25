package lc25;

import battlecode.common.*;

/** Movement: greedy step toward the target, bug-style wall following when blocked.
 *  Avoids known enemy tower ranges unless told otherwise, and prefers our own paint (no upkeep). */
public class Nav {
    static MapLocation dest;
    static boolean following, rightHand;
    static Direction fdir;
    static int startDist, followTurns;
    static boolean avoidTowers = true;

    static MapLocation[] et = new MapLocation[8];
    static int[] etr = new int[8];
    static int net;

    /** collect enemy towers near me once per turn */
    static void prepare() {
        net = 0;
        MapLocation h = G.here;
        for (int s = Mem.nRuin; --s >= 0; ) {
            if (Mem.owner[s] != 2) continue;
            MapLocation t = Mem.ruin[s];
            if (h.distanceSquaredTo(t) <= 64 && net < 8) {
                et[net] = t;
                etr[net] = Mem.ttype[s] == 2 ? 16 : 9;
                net++;
            }
        }
    }

    static boolean safe(MapLocation l) {
        if (!avoidTowers) return true;
        for (int k = net; --k >= 0; ) if (l.distanceSquaredTo(et[k]) <= etr[k]) return false;
        return true;
    }

    static boolean inTowerRange(MapLocation l) {
        for (int k = net; --k >= 0; ) if (l.distanceSquaredTo(et[k]) <= etr[k]) return true;
        return false;
    }

    static boolean canGo(Direction d) {
        return G.rc.canMove(d) && safe(G.here.add(d));
    }

    static int stepCost(MapLocation n) {
        int c = Mem.code(n.x, n.y);
        if (c == Mem.ENEMY) return 6;
        if (c == Mem.EMPTY || c == Mem.UNK) return 2;
        return 0;
    }

    static void move(Direction d) throws GameActionException {
        G.rc.move(d);
        G.here = G.rc.getLocation();
    }

    /** one step toward t; returns true if moved */
    static boolean goTo(MapLocation t) throws GameActionException {
        if (t == null || !G.rc.isMovementReady()) return false;
        if (dest == null || !dest.equals(t)) {
            dest = t;
            following = false;
        }
        MapLocation h = G.here;
        if (h.equals(t)) return false;
        int cur = h.distanceSquaredTo(t);
        Direction d = h.directionTo(t);
        if (!following) {
            Direction best = null;
            int bs = 1 << 30;
            Direction[] cand = {d, d.rotateLeft(), d.rotateRight()};
            for (Direction c : cand) {
                if (!canGo(c)) continue;
                MapLocation n = h.add(c);
                int nd = n.distanceSquaredTo(t);
                if (nd >= cur) continue;
                int s = nd * 4 + stepCost(n);
                if (s < bs) { bs = s; best = c; }
            }
            if (best != null) { move(best); return true; }
            // blocked by a robot only? wait a turn rather than circling
            MapLocation n = h.add(d);
            if (G.rc.onTheMap(n) && G.rc.canSenseLocation(n) && G.rc.isLocationOccupied(n) && Mem.code(n.x, n.y) != Mem.WALL
                    && G.rand(3) != 0 && cur > 2) return false;
            following = true;
            startDist = cur;
            fdir = d;
            followTurns = 0;
            rightHand = G.rand(2) == 0;
        }
        followTurns++;
        if (followTurns > 30 + G.W) { following = false; return false; }
        if (cur < startDist && canGo(d)) {
            following = false;
            move(d);
            return true;
        }
        Direction c = rightHand ? fdir.rotateRight().rotateRight() : fdir.rotateLeft().rotateLeft();
        for (int i = 0; i < 8; i++) {
            if (canGo(c)) {
                move(c);
                fdir = c;
                return true;
            }
            c = rightHand ? c.rotateLeft() : c.rotateRight();
        }
        return false;
    }

    /** step away from a point (used to leave tower range or flee) */
    static boolean away(MapLocation from) throws GameActionException {
        if (!G.rc.isMovementReady()) return false;
        MapLocation h = G.here;
        Direction best = null;
        int bs = -1;
        for (Direction c : G.DIRS) {
            if (!G.rc.canMove(c)) continue;
            MapLocation n = h.add(c);
            int s = n.distanceSquaredTo(from) * 4 - stepCost(n);
            if (s > bs) { bs = s; best = c; }
        }
        if (best != null && bs > h.distanceSquaredTo(from) * 4 - stepCost(h)) { move(best); return true; }
        return false;
    }

    // exploration target, kept until reached or stale
    static MapLocation exploreT;
    static int exploreSince;

    static MapLocation explore() {
        MapLocation h = G.here;
        if (exploreT == null || h.distanceSquaredTo(exploreT) <= 8 || G.round - exploreSince > 45) {
            int r = G.rand(10);
            if (r < 3 && G.home != null) exploreT = Mem.mirror(G.home);
            else exploreT = new MapLocation(G.rand(G.W), G.rand(G.H));
            exploreSince = G.round;
        }
        return exploreT;
    }
}
