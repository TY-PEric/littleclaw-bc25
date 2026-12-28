package lc25;

import battlecode.common.*;

/** Start of every unit turn (sense, read messages) and small shared helpers. */
public class Unit {
    /** the turn I am born, before I read the map (that takes this turn and most of the next): one step toward the middle of the map, on our paint so that I can hear the tower */
    static void firstStep(RobotController rc) throws GameActionException {
        if (rc.getType().isTowerType() || !rc.isMovementReady()) return;
        MapLocation h = rc.getLocation();
        Direction d = h.directionTo(new MapLocation(rc.getMapWidth() / 2, rc.getMapHeight() / 2));
        for (int k = 3; --k >= 0; ) {
            Direction e = k == 2 ? d : k == 1 ? d.rotateLeft() : d.rotateRight();
            if (e != Direction.CENTER && rc.canMove(e) && rc.senseMapInfo(h.add(e)).getPaint().isAlly()) { rc.move(e); return; }
        }
    }

    static void start(String role) throws GameActionException {
        G.role = role;
        G.prof();
        // lc25el: whole vision every turn (Mem.scan's fast path; before, every other turn and at a ruin), r2 8 on the first
        G.fullScan = G.round != G.spawnRound;
        Mem.scan(G.fullScan ? -1 : 8);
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
        Mem.guessTowers();   // lc25
        Mem.ruinPass(G.type == UnitType.MOPPER ? Plan.CLEAN_SEEK_R : Plan.SEEK_R, G.type == UnitType.SOLDIER ? null : Jobs.skipClean);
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
                    if (s >= 0) { Mem.setRuin(s, 1, Mem.typeCode(tt), 500, G.round + 1); Mem.tpAt[s] = G.round; }   // ne01
                    G.trig[2]++;
                    return;
                }
            }
        }
    }

    /** walk to ally tower t and take paint; returns false if t turned out unusable */
    static boolean refill(MapLocation t) throws GameActionException {
        if (t == null) return false;
        t = onTheWay(t);
        // lc25dq: a tower in sight with too little for a trip: wait within r2 8 of it where no ally touches me, and step
        // next to it once it holds enough (lc25dp: units queued next to dry towers, each turn the tower and the other
        // waiters cost 1 paint apiece; 42 turns a game ended at 0 paint next to our own tower). A dry tower that can
        // blow itself up and rebuild still wants someone next to it (Jobs: wait rebuild).
        if (G.rc.canSenseLocation(t)) {
            RobotInfo tw = G.rc.senseRobotAtLocation(t);
            if (tw != null && tw.team == G.me) {
                int s = Mem.slotAt(t);
                if (s >= 0) { Mem.tpaint[s] = tw.paintAmount; Mem.tpAt[s] = G.round; }
                int want = G.type.paintCapacity - G.rc.getPaint();
                boolean rb = s >= 0 && G.rc.getMoney() >= Plan.REBUILD_CHIPS && Mem.rebuildable(s);
                if (tw.paintAmount < Math.min(want, Plan.STEP_IN) && !rb) {
                    if (G.here.distanceSquaredTo(t) > Plan.WAIT_R2) Nav.goTo(t);
                    else settle(t, Plan.WAIT_R2);
                    return true;
                }
            }
        }
        if (G.here.distanceSquaredTo(t) > 2) Nav.goTo(t);
        if (G.rc.canSenseLocation(t)) {
            RobotInfo tw = G.rc.senseRobotAtLocation(t);
            int s = Mem.slotAt(t);
            if (tw == null || tw.team != G.me) {
                if (s >= 0) Mem.setRuin(s, tw == null ? 0 : 2, tw == null ? 0 : Mem.typeCode(tw.type), 0, G.round);
                return false;
            }
            if (s >= 0) { Mem.tpaint[s] = tw.paintAmount; Mem.tpAt[s] = G.round; }
            if (G.here.distanceSquaredTo(t) <= 2) {
                int want = G.type.paintCapacity - G.rc.getPaint();
                int amt = Math.min(want, tw.paintAmount);
                if (amt > 0 && Clock.getBytecodesLeft() >= 250 && G.rc.canTransferPaint(t, -amt)) {   // ne05
                    G.rc.transferPaint(t, -amt);
                    if (s >= 0) Mem.tpaint[s] = tw.paintAmount - amt;
                }
            }
        }
        return true;
    }

    /** lc25dc supply: a unit next to a tower of ours that holds more than a soldier's worth of paint takes the surplus,
     *  up to full (an action). lc25db: 9 times a game (r1-200) a soldier under 120 paint passed within 2 of a tower
     *  holding 100+, and half of those walked back 4+ steps to refill within 40 rounds. The tower keeps TOPUP_KEEP for
     *  the next soldier. */
    static final int TOPUP_KEEP = 200, TOPUP_MIN = 20, TOPUP_IDLE_MIN = 15;   // ne05

    static void topUp() throws GameActionException {
        topUp(false);   // ne01
    }
    static void topUp(boolean beforeMove) throws GameActionException {
        if (!Mem.adjTower || !G.rc.isActionReady() || Clock.getBytecodesLeft() < 1500) return;   // ne05
        int paint = G.rc.getPaint(), cap = G.type.paintCapacity;
        int minTake = beforeMove ? TOPUP_MIN : TOPUP_IDLE_MIN;   // ne01
        if (cap - paint < minTake) return;
        MapLocation h = G.rc.getLocation();
        RobotInfo[] rs = Mem.robots;
        if (rs == null) return;
        int chips = G.rc.getMoney();   // ne01
        int nTow = G.rc.getNumberTowers();   // ne05
        boolean lean = Plan.lean();
        for (int k = rs.length; --k >= 0; ) {
            RobotInfo r = rs[k];
            if (r.team != G.me || !r.type.isTowerType() || h.distanceSquaredTo(r.location) > 2) continue;
            RobotInfo tw = G.rc.senseRobotAtLocation(r.location);
            if (tw == null || tw.team != G.me) continue;
            boolean isPaintT = tw.type.paintPerTurn > 0;   // ne01
            boolean keepForSpawn = G.round <= 5 || (isPaintT && (lean   // ne05
                    ? chips >= (G.BIG ? 1250 : Plan.LEAN_IDLE_CHIPS)
                    : chips >= (nTow < 25 ? 900 : 200)));   // ne05
            int keep = keepForSpawn ? TOPUP_KEEP : 0;
            int amt = Math.min(cap - paint, tw.paintAmount - keep);
            if (amt < minTake || Clock.getBytecodesLeft() < 250 || !G.rc.canTransferPaint(tw.location, -amt)) continue;   // ne05
            G.rc.transferPaint(tw.location, -amt);
            int s = Mem.slotAt(tw.location);
            if (s >= 0) { Mem.tpaint[s] = tw.paintAmount - amt; Mem.tpAt[s] = G.round; }   // ne01
            G.trig[6]++;
            return;
        }
    }

    /** lc25dx: on a refill trip, a tower of ours next to me that holds 30+ (or what I still want) gives it now, whichever
     *  tower the trip is for; one in sight that holds the tower-min for my type and is nearer than the target becomes the
     *  target. lc25dv: of the moppers that starved, 44% had such a tower in sight in their last 15 turns with paint and
     *  16% stood next to one holding 30+ (the trip was for another tower); at 0, the tower within 4 tiles held 98 on
     *  average. Towers in Mem.robots (sensed this turn) only; returns the target to go on with. */
    static MapLocation onTheWay(MapLocation t) throws GameActionException {
        RobotInfo[] rs = Mem.robots;
        if (rs == null || Clock.getBytecodesLeft() < 2500) return t;
        MapLocation h = G.here, better = null;
        int dT = G.cheb(h, t) - 1, min = Plan.towerMinPaint(G.type);
        for (int k = rs.length; --k >= 0; ) {
            RobotInfo r = rs[k];
            if (r.team != G.me || !r.type.isTowerType()) continue;
            MapLocation l = r.location;
            if (l.equals(t)) continue;
            int want = G.type.paintCapacity - G.rc.getPaint();
            if (h.distanceSquaredTo(l) <= 2 && want > 0 && r.paintAmount >= Math.min(want, Plan.STEP_IN) && G.rc.isActionReady()) {
                int amt = Math.min(want, r.paintAmount);
                if (Clock.getBytecodesLeft() >= 250 && G.rc.canTransferPaint(l, -amt)) {   // ne05
                    G.rc.transferPaint(l, -amt);
                    int s = Mem.slotAt(l);
                    if (s >= 0) { Mem.tpaint[s] = r.paintAmount - amt; Mem.tpAt[s] = G.round; }
                    G.trig[7]++;
                    continue;
                }
            }
            if (r.paintAmount >= min) {
                int d = G.cheb(h, l);
                if (d < dT) { dT = d; better = l; }
            }
        }
        if (better == null) return t;
        Jobs.set(Plan.REFILL, better, "nearer tower");
        return better;
    }

    static int[] sax = new int[16], say = new int[16];

    /** lc25ca: a unit that would stand still this turn picks the best of here and the 8 tiles around it: its work at
     *  w stays within r2 (w null: anywhere), fewer allies within r2 2 (units and towers: each costs a paint at the end
     *  of every turn, two on enemy paint), our paint under it (neutral costs 1, enemy 2, moppers twice), no known
     *  enemy tower range. Moves only if strictly better. Against the champion our units ended a turn next to 0.53
     *  allies and lost 0.58 paint a turn to it; the champion's 0.25 and 0.26. About 500-1500 bytecodes. */
    /** lc25dq health check 3: a unit that has not moved this turn steps to the neighbour that loses the least paint at the
     *  end of the turn (allies within r2 2, towers too; paint under it), no farther from its job's target than now. The
     *  refill wait places itself (refill). Not below 3% paint: a step there slows the next one (cooldown +98%). */
    static void standOff() throws GameActionException {
        // lc25du: units on the way to refill too (368 refill turns a game stood next to an ally), not next to the tower
        // they take paint from
        if ((Jobs.job == Plan.REFILL && (Jobs.tgt == null || G.here.distanceSquaredTo(Jobs.tgt) <= 2))
                || !G.rc.isMovementReady() || Clock.getBytecodesLeft() < 3500) return;   // ne05
        if (G.rc.getPaint() * 100 < 3 * G.type.paintCapacity) return;
        MapLocation w = Jobs.tgt;
        if (G.type == UnitType.MOPPER && Jobs.job == Plan.CLEAN && Mopper.work != null) w = Mopper.work;
        else if (G.type == UnitType.SPLASHER && Micro.goal != null) w = Micro.goal;
        settle(w, w == null ? 0 : Math.max(2, G.here.distanceSquaredTo(w)));
    }

    static boolean settle(MapLocation w, int r2) throws GameActionException {
        if (!G.rc.isMovementReady() || Clock.getBytecodesLeft() < 3000) return false;   // ne05
        MapLocation h = G.here;
        int hx = h.x, hy = h.y, n = 0;
        RobotInfo[] rs = Mem.robots;
        for (int k = rs.length; --k >= 0; ) {
            RobotInfo r = rs[k];
            if (r.team != G.me) continue;
            MapLocation l = r.location;
            int dx = l.x - hx, dy = l.y - hy;
            if (dx < -2 || dx > 2 || dy < -2 || dy > 2) continue;
            sax[n] = dx;
            say[n] = dy;
            if (++n == 16) break;
        }
        int mm = G.type == UnitType.MOPPER ? 2 : 1;
        int bs = spotCost(hx, hy, 0, 0, n, mm), best = -1;
        if (bs == 0) return false;
        for (int d = 8; --d >= 0; ) {
            int dx = Nav.DX[d], dy = Nav.DY[d], x = hx + dx, y = hy + dy;
            if (w != null) {
                int ex = w.x - x, ey = w.y - y;
                if (ex * ex + ey * ey > r2) continue;
            }
            if (!G.rc.canMove(Nav.DIR[d])) continue;
            int c = spotCost(x, y, dx, dy, n, mm);
            if (c >= bs || (Mem.net > 0 && Nav.inTowerRange(new MapLocation(x, y)))) continue;
            bs = c;
            best = d;
        }
        if (best < 0) return false;
        Nav.move(Nav.DIR[best]);
        Nav.why = 's';
        return true;
    }

    /** paint lost at the end of a turn on (x, y), which is (sx, sy) from me, with the n allies in sax/say */
    static int spotCost(int x, int y, int sx, int sy, int n, int mm) {
        int a = 0;
        for (int k = n; --k >= 0; ) {
            int ex = sax[k] - sx, ey = say[k] - sy;
            if (ex >= -1 && ex <= 1 && ey >= -1 && ey <= 1) a++;
        }
        int c = Mem.tile[y * G.W + x] & 7;
        if (c == Mem.ENEMY) return 2 * a + 2 * mm;
        if (c == Mem.EMPTY || c == Mem.UNK) return a + mm;
        return a;
    }

    /** as many of my kind nearer to a dirty ruin than I as its enemy tiles in sight need */
    static boolean enough(MapLocation ru) {
        int d = G.here.distanceSquaredTo(ru);
        if (d > 41) {   // out of sight: two of us nearer to it will do
            if (G.type != UnitType.SPLASHER) return false;
            RobotInfo[] rs = Mem.robots;
            int n = 0;
            for (int k = rs.length; --k >= 0; ) {
                RobotInfo r = rs[k];
                if (r.type == UnitType.SPLASHER && r.team == G.me && r.paintAmount >= 100 && r.location.distanceSquaredTo(ru) < d && ++n == 2) return true;
            }
            return false;
        }
        long m = 31L << ru.x - 2;
        int e = 0, H = G.H;
        for (int y = ru.y - 2, z = y + 5; y < z; y++) if (y >= 0 && y < H) e += Long.bitCount(Mem.bbE[y] & m);
        if (e == 0) return false;
        int need = G.type == UnitType.MOPPER ? 1 + (e + 3) / 6 : e < 10 ? 1 : 2;
        RobotInfo[] rs = Mem.robots;
        for (int k = rs.length; --k >= 0; ) {
            RobotInfo r = rs[k];
            if (r.type != G.type || r.team != G.me || r.paintAmount == 0) continue;
            int q = r.location.distanceSquaredTo(ru);
            if (q <= 8 && (q < d || q == d && r.ID < G.id) && --need == 0) return true;
        }
        return false;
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
