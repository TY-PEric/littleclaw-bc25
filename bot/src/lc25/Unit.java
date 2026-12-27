package lc25;

import battlecode.common.*;

/** Start of every unit turn (sense, read messages) and small shared helpers. */
public class Unit {
    static void start(String role) throws GameActionException {
        G.role = role;
        G.prof();
        // whole vision every other turn and while working on a pattern, r2 8 otherwise (saves about 3000 bytecodes).
        // Spawn turn: Mem.init already spent about W*H bytecodes, so big maps take the small scan and read all next turn.
        // Splashers read everything only on turns they can splash (the splash scores tiles up to r2 16).
        boolean full;
        if (G.round == G.spawnRound) full = G.W * G.H <= 1600;
        else if (G.round == G.spawnRound + 1) full = true;
        else if (G.type == UnitType.SPLASHER) full = G.rc.isActionReady() && G.rc.getPaint() >= 50;
        else full = ((G.round + G.id) & 1) == 0 || Jobs.job == Plan.TOWER || Jobs.job == Plan.SRP || Jobs.job == Plan.CLEAN;
        G.fullScan = full;
        Mem.scan(full ? -1 : 8);
        G.prof();
        Mem.senseUnits();
        G.prof();
        if (G.home == null) {
            RobotInfo[] rs = Mem.robots;
            int bd = 1 << 30;
            for (int k = rs.length; --k >= 0; ) {
                RobotInfo r = rs[k];
                if (r.team == G.me && r.type.isTowerType()) {
                    int d = G.here.distanceSquaredTo(r.location);
                    if (d < bd) { bd = d; G.home = r.location; }
                }
            }
            if (G.home == null) G.home = G.here;
        }
        Comms.read();
        if (G.BIG && G.round != G.spawnRound) Mem.markCells();   // v1.13 expansion
        Mem.mirrorRuins();   // v1.12 towers
        Mem.ruinPass(G.type == UnitType.MOPPER ? Plan.CLEAN_SEEK_R : Plan.SEEK_R, G.type == UnitType.MOPPER ? Jobs.skipClean : null);
        completeAdjacent();
        G.prof();
    }

    /** v1.5: finish any ruin next to me whose pattern is already complete (a tower that just blew itself up to be
     *  rebuilt, or one a teammate painted). Completing needs no cooldown and no paint, only the 1000 chips. */
    static void completeAdjacent() throws GameActionException {
        if (G.rc.getMoney() < 1000) return;
        MapLocation[] rs = G.rc.senseNearbyRuins(2);
        for (int k = rs.length; --k >= 0; ) {
            MapLocation r = rs[k];
            if (G.rc.canSenseRobotAtLocation(r)) continue;
            for (UnitType tt : Soldier.TOWER_TYPES) {
                if (G.rc.canCompleteTowerPattern(tt, r)) {
                    G.rc.completeTowerPattern(tt, r);
                    int s = Mem.slotAt(r);
                    if (s >= 0) Mem.setRuin(s, 1, Mem.typeCode(tt), 500, G.round + 1);
                    G.trig[2]++;
                    return;
                }
            }
        }
    }

    /** walk to ally tower t and take paint; returns false if t turned out unusable */
    static boolean refill(MapLocation t) throws GameActionException {
        if (t == null) return false;
        if (G.here.distanceSquaredTo(t) > 2) Nav.goTo(t);
        if (G.rc.canSenseLocation(t)) {
            RobotInfo tw = G.rc.senseRobotAtLocation(t);
            int s = Mem.slotAt(t);
            if (tw == null || tw.team != G.me) {
                if (s >= 0) Mem.setRuin(s, tw == null ? 0 : 2, tw == null ? 0 : Mem.typeCode(tw.type), 0, G.round);
                return false;
            }
            if (s >= 0) Mem.tpaint[s] = tw.paintAmount;
            if (G.here.distanceSquaredTo(t) <= 2) {
                int want = G.type.paintCapacity - G.rc.getPaint();
                int amt = Math.min(want, tw.paintAmount);
                if (amt > 0 && G.rc.canTransferPaint(t, -amt)) {
                    G.rc.transferPaint(t, -amt);
                    if (s >= 0) Mem.tpaint[s] = tw.paintAmount - amt;
                }
            }
        }
        return true;
    }

    static int alliesNear(MapLocation l, int r2) {
        RobotInfo[] rs = Mem.robots;
        int n = 0;
        for (int k = rs.length; --k >= 0; ) {
            RobotInfo r = rs[k];
            if (r.team == G.me && !r.type.isTowerType() && r.location.distanceSquaredTo(l) <= r2) n++;
        }
        return n;
    }

    static int soldiersNear(MapLocation l, int r2) {
        return typeNear(l, r2, UnitType.SOLDIER);
    }

    static int typeNear(MapLocation l, int r2, UnitType t) {
        RobotInfo[] rs = Mem.robots;
        int n = 0;
        for (int k = rs.length; --k >= 0; ) {
            RobotInfo r = rs[k];
            if (r.team == G.me && r.type == t && r.location.distanceSquaredTo(l) <= r2) n++;
        }
        return n;
    }

    static boolean onMap(int x, int y) {
        return x >= 0 && y >= 0 && x < G.W && y < G.H;
    }
}
