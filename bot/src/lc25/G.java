package lc25;

import battlecode.common.*;

/** Globals shared by every unit: identity, map size, RNG, the WHY indicator string. */
public class G {
    static final boolean DEV = true;
    static RobotController rc;
    static Team me, opp;
    static int W, H, round, id, spawnRound;
    // v1.13 expansion: the shared seen-cell map, exploring headings and scouts only on maps of at least 2400 tiles.
    // On 24 champion maps they gave the big maps more towers and paint (Leaf 19 -> 26%, giver 27 -> 36% at round 200)
    // and cost the small ones (Castle 46 -> 29%, Terminal 51 -> 33%), where every ruin is seen early anyway.
    static boolean BIG;
    static MapLocation here;
    static UnitType type;
    static MapLocation home;          // ally tower nearest to where I was born
    static int exceptions;
    static int[] trig = new int[9];   // trigger counters for new code paths (shown in WHY when DEV)
    static String lastErr = "";
    static int seed;
    static final Direction[] DIRS = {Direction.NORTH, Direction.NORTHEAST, Direction.EAST, Direction.SOUTHEAST,
            Direction.SOUTH, Direction.SOUTHWEST, Direction.WEST, Direction.NORTHWEST};
    static final Direction[] CARD = {Direction.NORTH, Direction.EAST, Direction.SOUTH, Direction.WEST};

    // WHY string: role|task|target|reason  (shown in the client and kept in the replay)
    static String role = "?", task = "-", reason = "";
    static MapLocation tgt;

    static void init(RobotController r) throws GameActionException {
        rc = r;
        me = r.getTeam();
        opp = me.opponent();
        W = r.getMapWidth();
        H = r.getMapHeight();
        BIG = W * H >= 2400;
        id = r.getID();
        spawnRound = r.getRoundNum();
        seed = id * 48271 + 11;
        if (seed == 0) seed = 1;
        here = r.getLocation();
        type = r.getType();
        prof();
        Mem.init();
        prof();
    }

    static void startTurn() {
        round = rc.getRoundNum();
        here = rc.getLocation();
        type = rc.getType();
    }

    static int rand(int n) {
        seed ^= seed << 13;
        seed ^= seed >>> 17;
        seed ^= seed << 5;
        return (seed >>> 1) % n;
    }

    static void why(String t, MapLocation g, String r) {
        task = t;
        tgt = g;
        reason = r;
    }

    // bytecode checkpoints (DEV): prof(i) stores Clock.getBytecodeNum() at stage i of this turn
    static int[] bc = new int[8];
    static boolean fullScan;   // this turn's Mem.scan read the whole vision
    static int nbc;

    static void prof() {
        if (nbc < 8) bc[nbc++] = Clock.getBytecodeNum();
    }

    static void endTurn() {
        String s = role + "|" + task + "|" + (tgt == null ? "-" : tgt.x + "," + tgt.y) + "|" + reason;
        if (DEV && nbc > 0 && (round == spawnRound || Clock.getBytecodeNum() > 12000)) {
            s += "|BC";
            for (int i = 0; i < nbc; i++) s += " " + bc[i];
            s += " end " + Clock.getBytecodeNum();
        }
        nbc = 0;
        if (exceptions > 0) s += "|EX" + exceptions + " " + lastErr;
        if (DEV && (trig[0] | trig[1] | trig[2] | trig[3] | trig[4] | trig[5] | trig[6] | trig[7] | trig[8]) != 0)
            s += "|TR " + trig[0] + " " + trig[1] + " " + trig[2] + " " + trig[3] + " " + trig[4] + " " + trig[5] + " " + trig[6] + " " + trig[7] + " " + trig[8];
        rc.setIndicatorString(s);
    }

    static String tname(UnitType t) {
        switch (t) {
            case SOLDIER: return "soldier";
            case SPLASHER: return "splasher";
            case MOPPER: return "mopper";
            default: return "tower";
        }
    }

    static int dist(MapLocation a, MapLocation b) {
        return a.distanceSquaredTo(b);
    }

    static int cheb(MapLocation a, MapLocation b) {
        int dx = a.x - b.x, dy = a.y - b.y;
        if (dx < 0) dx = -dx;
        if (dy < 0) dy = -dy;
        return dx > dy ? dx : dy;
    }
}
