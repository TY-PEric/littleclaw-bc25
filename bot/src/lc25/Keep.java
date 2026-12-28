package lc25;

import battlecode.common.*;

/** The forge (lc25eo): chips into paint. A level-one money tower (or the starting one) with a right ring and under 200 paint blows
 *  itself up once there are 2000 chips (Tower.rebuild), and the unit next to it builds it again (Unit.completeAdjacent): 1000 chips for 500
 *  paint and full health. Against the champion, rounds 201-300, 2000+ chips lay about 36% of the time while nearly all money
 *  towers were dry, and none could go: over 55% of the rings lies one of our own resource patterns, 14% are right with nobody next
 *  to them, 10% a soldier could mend.
 *  Here: which money towers stay free of new patterns that disagree with their ring (forges), and what a soldier with nothing to
 *  do does at one: mend the ring, stand by, step next to it when the chips come or enemy soldiers are at it. */
public class Keep {
    static final int ROUND = 60, FAR = 12, CHIPS = 1300;

    // ---------------- which rings stay free of patterns ----------------
    static int f0 = -1, f1 = -1, fAt = -100;   // slots of the forges as I know them, the round I last chose them
    static final int[] cs = new int[5], ck = new int[5];

    /** tiles to paint in the ring of our tower in slot k by memory; 99: enemy paint in it, or one of our resource patterns, begun or
     *  done, over a wrong tile */
    static int left(int k) {
        MapLocation l = Mem.ruin[k];
        if (!Pat.inside(l)) return 99;
        Pat.look(l.x, l.y, Pat.OF[Mem.ttype[k]], Pat.RING);
        if (Pat.en != 0) return 99;
        int m = Pat.wrong;
        return m == 0 ? 0 : (m & Pat.srpTiles(l.x, l.y)) != 0 ? 99 : Integer.bitCount(m);
    }

    /** the money towers nearest to the middle of the map whose ring is right as far as I know: 1, on big maps 2 (12+ steps apart) */
    static void forges() {
        if (G.round - fAt < 10) return;
        fAt = G.round;
        f0 = f1 = -1;
        int n = 0, cx = G.W - 1, cy = G.H - 1;
        int[] sl = cs, key = ck;
        for (int k = Mem.nRuin; --k >= 0; ) {
            if (Mem.owner[k] != 1 || Mem.ttype[k] != 1 || Mem.noRb[k] == Integer.MAX_VALUE) continue;
            MapLocation l = Mem.ruin[k];
            int a = 2 * l.x - cx, b = 2 * l.y - cy, d = a * a + b * b, i;
            if (n < 5) i = n++;
            else if (key[4] <= d) continue;
            else i = 4;
            for (; i > 0 && key[i - 1] > d; i--) { key[i] = key[i - 1]; sl[i] = sl[i - 1]; }
            key[i] = d;
            sl[i] = k;
        }
        int bl = 99, bk = -1;
        for (int i = 0; i < n; i++) {
            if (f0 >= 0 && G.cheb(Mem.ruin[f0], Mem.ruin[sl[i]]) < 12) continue;
            int m = left(sl[i]);
            if (m > 0) { if (m < bl) { bl = m; bk = sl[i]; } continue; }
            if (f0 < 0) { f0 = sl[i]; if (!G.BIG) return; }
            else { f1 = sl[i]; return; }
        }
        if (f0 < 0) f0 = bk;   // none is right: the one with the least to mend
    }

    /** a resource pattern centred at c leaves the forges' rings right */
    static boolean clear(MapLocation c) {
        return (f0 < 0 || Soldier.ringOk(f0, c)) && (f1 < 0 || Soldier.ringOk(f1, c));
    }

    // ---------------- the soldier at a tower ----------------
    static int s = -1, lookAt = -100, dup, dupId, heldAt = -1;    // the tower I keep, when I last looked for one, turns the same other soldier stood nearer, the last round hold() said yes
    static final int[] no = new int[Mem.MAXR];   // a tower to leave alone until this round

    /** still mine: ours, level one, not left to another soldier, chips about */
    static boolean hold() {
        int r = G.round;
        if (s < 0) return false;
        if (Mem.owner[s] == 1 && Mem.noRb[s] != Integer.MAX_VALUE && no[s] <= r && (s == f0 || s == f1 || G.rc.getMoney() >= 900)) {
            MapLocation l = Mem.ruin[s];
            int o = other(l, G.cheb(G.here, l));
            dup = o == 0 ? 0 : (o == dupId ? dup + 1 : 1);
            dupId = o;
            if (dup < 8) { heldAt = r; return true; }
            no[s] = r + 60;
        }
        s = -1;
        return false;
    }

    /** the tower a soldier with nothing to do keeps, or null */
    static MapLocation find() {
        int r = G.round;
        if (s >= 0) return Mem.ruin[s];
        if (G.rc.getMoney() < CHIPS || r - lookAt < 5) return null;
        lookAt = r;
        MapLocation h = G.here;
        int best = 1 << 20;
        for (int k = Mem.nRuin; --k >= 0; ) {
            if (Mem.owner[k] != 1 || Mem.ttype[k] == 2 || Mem.noRb[k] == Integer.MAX_VALUE || no[k] > r) continue;
            if (r >= Plan.PUSH_FROM && k != f0 && k != f1) continue;   // so1: chips pay for one forge at a time
            MapLocation l = Mem.ruin[k];
            int d = G.cheb(h, l);
            if (d > FAR || d >= best || out(k, l, d)) continue;
            int m = left(k);
            if (m == 99) continue;
            d += m + (Mem.ttype[k] == 0 ? 5 : 0) + (Mem.tpaint[k] >= 200 ? 4 : 0) - (k == f0 || k == f1 ? 6 : 0);
            if (d < best) { best = d; s = k; }
            if (Clock.getBytecodesLeft() < 3000) break;
        }
        dup = 0;
        return s < 0 ? null : Mem.ruin[s];
    }

    static boolean out(int k, MapLocation l, int d) {
        if (other(l, d) != 0) { no[k] = G.round + (d <= 4 ? 60 : 15); return true; }
        return Jobs.isNoWay(l) || (Mem.net > 0 && Nav.inTowerRange(l));
    }

    /** the soldier of ours that stands by it, nearer than I am, or 0 */
    static int other(MapLocation l, int d) {
        RobotInfo[] rs = Mem.robots;
        for (int k = rs.length; --k >= 0; ) {
            RobotInfo o = rs[k];
            if (o.type != UnitType.SOLDIER || o.team != G.me) continue;
            int e = G.cheb(o.location, l);
            if (e <= 3 && (e < d || (e == d && o.ID < G.id))) return o.ID;
        }
        return 0;
    }

    static boolean hot;   // the forge I look at is dry and the chips are near: worth more than most jobs

    /** a forge within FAR steps that no soldier stands by (one of ours is worth ten soldiers' work there), or null */
    static MapLocation call() {
        int chips = G.rc.getMoney(), best = FAR + 1, bk = -1;
        if (s < 0 && chips < CHIPS) return null;
        for (int i = 0; i < 2; i++) {
            int k = i == 0 ? f0 : f1;
            if (k < 0 || Mem.owner[k] != 1 || no[k] > G.round) continue;
            MapLocation l = Mem.ruin[k];
            int d = G.cheb(G.here, l);
            if (k == s) d = 0;
            if (d >= best || (k != s && out(k, l, d))) continue;
            best = d;
            bk = k;
        }
        if (bk < 0) return null;
        s = bk;
        hot = chips >= Plan.REBUILD_CHIPS - 300 && Mem.tpaint[bk] < 200;
        return Mem.ruin[bk];
    }

    static void turn(MapLocation c) throws GameActionException {
        int k = Mem.slotAt(c), m = k < 0 ? 99 : left(k);
        if (m == 99) {   // enemy paint, or a pattern came over it: not for me
            if (k >= 0) no[k] = G.round + 20;
            s = -1;
            Jobs.set(Plan.EXPLORE, null, "ring lost");
            Micro.paintAny();
            return;
        }
        int wrong = Pat.wrong, ox = c.x - G.here.x, oy = c.y - G.here.y, d = ox * ox + oy * oy;
        if (m > 0) {
            int q = wrong & Pat.disc(Pat.HW9, 3, ox, oy);
            if (q != 0 && G.rc.isActionReady() && G.rc.getPaint() >= 5 && Soldier.dab(c.x, c.y, Pat.nearest(q, -ox, -oy))) {
                wrong = Pat.wrong;
                m--;
                G.why("keep", c, "mend, " + m + " left");
            } else G.why("keep", c, "to mend " + m);
            if (m > 0) {
                int b = Integer.numberOfTrailingZeros(Pat.nearest(wrong, -ox, -oy));
                MapLocation l = new MapLocation(c.x + b % 5 - 2, c.y + b / 5 - 2);
                if (G.here.distanceSquaredTo(l) > 5) Nav.goTo(l);
                return;
            }
        }
        // the ring is right: next to it when it is about to go or in danger, else by it where no ally touches me
        boolean near = (G.rc.getMoney() >= Plan.REBUILD_CHIPS - 300 && Mem.tpaint[k] < (Mem.ttype[k] == 1 ? 200 : Plan.REBUILD_PAINT)) || (GUARD && foes());
        if (d > (near ? 2 : 8)) Nav.goTo(c);
        else Unit.settle(c, near ? 2 : 8);
        G.why("keep", c, near ? "next to it" : "stand by");
        if (Clock.getBytecodesLeft() > 3000) Micro.paintAny();   // ne05
    }

    static final boolean GUARD = true;

    /** enemy soldiers in sight, and the chips to put the tower up again */
    static boolean foes() {
        if (Mem.nEnemyUnits == 0 || G.rc.getMoney() < 1000) return false;
        RobotInfo[] rs = Mem.robots;
        for (int k = rs.length; --k >= 0; ) if (rs[k].type == UnitType.SOLDIER && rs[k].team != G.me) return true;
        return false;
    }
}
