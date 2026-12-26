package lc25;

import battlecode.common.*;

/** Helpers shared by soldiers, splashers and moppers. */
public class Unit {
    static void start(String role) throws GameActionException {
        G.role = role;
        G.prof();
        Mem.scan();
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
        Nav.prepare();
        G.prof();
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
        RobotInfo[] rs = Mem.robots;
        int n = 0;
        for (int k = rs.length; --k >= 0; ) {
            RobotInfo r = rs[k];
            if (r.team == G.me && r.type == UnitType.SOLDIER && r.location.distanceSquaredTo(l) <= r2) n++;
        }
        return n;
    }

    static boolean onMap(int x, int y) {
        return x >= 0 && y >= 0 && x < G.W && y < G.H;
    }
}
