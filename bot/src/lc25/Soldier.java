package lc25;

import battlecode.common.*;

/** Soldier execution: does whatever job Jobs gave it (build a tower, build a resource pattern, hit a tower,
 *  paint, explore, refill). Choosing the job is not done here. */
public class Soldier {
    // SRP sites we gave up on or finished: center y*W+x -> round until we skip it (lc25da: one entry per tile for the
    // centres off the 4-grid, allocated by the first search; the engine charges an array's length)
    static char[] srpSkip;   // lc25eh health: char[] from String.repeat (rounds < 65536)

    static void turn() throws GameActionException {
        Unit.start("SOL");
        Jobs.pick();
        G.prof();
        // combined test: a new soldier's first turn ran over the limit 55-62% of the time with the economy module
        // (lc25ad 14%); the rest of the turn then ran a round later on stale sensing. Skip the job instead.
        if (G.round == G.spawnRound && Clock.getBytecodesLeft() < 3800) { G.why("wait", null, "spawn turn short of bytecodes"); return; }
        // lc25dc supply: low on paint next to a tower with paint to spare: take it before working
        if (Jobs.job != Plan.REFILL && G.rc.getPaint() < 60) Unit.topUp();
        MapLocation t = Jobs.tgt;
        switch (Jobs.job) {
            case Plan.REFILL:
                if (!Unit.refill(t)) Jobs.set(Plan.EXPLORE, null, "tower gone");
                else if (G.here.distanceSquaredTo(t) <= 2) Unit.settle(t, 2);   // lc25ca: waiting at the tower: the least crowded side
                if (Jobs.rbWait > 0 && fixRing(t)) { G.trig[1]++; Jobs.rbWait = 1; }   // v1.9 supply, step 2: keep waiting while fixing
                if (Clock.getBytecodesLeft() > 2500) Micro.paintAny();   // lc25bf: an unguarded paint scan (~1.2k) after a walk ran turns over
                break;
            case Plan.TOWER: buildTower(t); break;
            case Plan.RING: ring(t); break;
            case Plan.SRP: buildSrp(t); break;
            case Plan.ATTACK: Micro.soldierHitTower(t); break;
            case Plan.PAINT:
                Micro.paintAny();
                if (G.here.distanceSquaredTo(t) > 2) Nav.goTo(t);
                if (Clock.getBytecodesLeft() > 2500) Micro.paintAny();
                break;
            default:
                Micro.paintAny();
                Nav.goTo(t);
                if (Clock.getBytecodesLeft() > 2500) Micro.paintAny();
                break;
        }
        if (Jobs.job != Plan.REFILL && Clock.getBytecodesLeft() > 1500) Unit.topUp();
        Unit.standOff();   // lc25dq health check 3
        G.prof();
        Comms.unitReport();
    }

    /** v1.9 supply, step 2: waiting next to a dry tower for it to rebuild, paint one tile of its ring that has the
     *  wrong ally colour or no paint (enemy paint needs a mopper); returns true if it painted */
    static boolean fixRing(MapLocation c) throws GameActionException {
        if (c == null || !G.rc.isActionReady()) return false;
        int s = Mem.slotAt(c);
        if (s < 0) return false;
        int tt = Mem.ttype[s];
        int pat = tt == 0 ? Mem.PAT_PAINT : (tt == 1 ? Mem.PAT_MONEY : Mem.PAT_DEF);
        MapLocation best = null;
        boolean bsec = false;
        int bd = 99;
        for (int dx = -2; dx <= 2; dx++) {
            for (int dy = -2; dy <= 2; dy++) {
                if (dx == 0 && dy == 0) continue;
                MapLocation l = new MapLocation(c.x + dx, c.y + dy);
                if (!G.rc.canSenseLocation(l)) continue;
                MapInfo mi = G.rc.senseMapInfo(l);
                PaintType p = mi.getPaint();
                if (p.isEnemy()) continue;
                boolean sec = ((pat >> ((dx + 2) * 5 + (dy + 2))) & 1) != 0;
                PaintType want = sec ? PaintType.ALLY_SECONDARY : PaintType.ALLY_PRIMARY;
                if (p == want) continue;
                PaintType mk = mi.getMark();   // v1.13: marked for one of our resource patterns: leave it
                if (mk != PaintType.EMPTY && mk != want) continue;
                int d = G.here.distanceSquaredTo(l);
                if (d < bd && G.rc.canAttack(l)) { bd = d; best = l; bsec = sec; }
            }
        }
        if (best == null) return false;
        G.rc.attack(best, bsec);
        G.why("refill", c, "fix ring " + best.x + "," + best.y);
        return true;
    }

    /** v1.9 supply, step 3: is there a level-two ally money tower in sight whose ring has a tile we can fix (wrong
     *  ally colour or empty, no enemy paint on it)? Sets Mem.ringSite; looks at most every 5 rounds. */
    static void ringCheck() throws GameActionException {
        if (G.round - Mem.ringSeen < 5) return;
        Mem.ringSeen = G.round;
        RobotInfo[] rs = Mem.robots;
        if (rs == null) return;
        for (int k = rs.length; --k >= 0; ) {
            RobotInfo r = rs[k];
            if (r.team != G.me || r.type != UnitType.LEVEL_TWO_MONEY_TOWER) continue;
            Mem.ringSite = ringNext(r.location) != null && !ringEnemy ? r.location : null;
            return;
        }
        if (Mem.ringSite != null && G.rc.canSenseLocation(Mem.ringSite)) Mem.ringSite = null;
    }

    static boolean ringEnemy;

    /** nearest tile of the money ring around c that we can fix, or null; ringEnemy = some ring tile has enemy paint */
    static MapLocation ringNext(MapLocation c) throws GameActionException {
        int pat = Mem.PAT_MONEY;
        MapLocation best = null;
        int bd = 1 << 30;
        ringEnemy = false;
        for (int dx = -2; dx <= 2; dx++) {
            for (int dy = -2; dy <= 2; dy++) {
                if (dx == 0 && dy == 0) continue;
                MapLocation l = new MapLocation(c.x + dx, c.y + dy);
                if (!G.rc.canSenseLocation(l)) continue;
                MapInfo mi = G.rc.senseMapInfo(l);
                if (!mi.isPassable()) continue;
                PaintType p = mi.getPaint();
                if (p.isEnemy()) { ringEnemy = true; continue; }
                boolean sec = ((pat >> ((dx + 2) * 5 + (dy + 2))) & 1) != 0;
                PaintType want = sec ? PaintType.ALLY_SECONDARY : PaintType.ALLY_PRIMARY;
                if (p == want) continue;
                PaintType mk = mi.getMark();   // v1.13: marked for one of our resource patterns: leave it
                if (mk != PaintType.EMPTY && mk != want) continue;
                int d = G.here.distanceSquaredTo(l);
                if (d < bd) { bd = d; best = l; ringSec = sec; }
            }
        }
        return best;
    }

    static boolean ringSec;

    static void ring(MapLocation c) throws GameActionException {
        MapLocation l = ringNext(c);
        if (l == null || ringEnemy) {
            Mem.ringSite = null;
            Jobs.set(Plan.EXPLORE, null, ringEnemy ? "ring has enemy paint" : "ring done");
            if (G.here.distanceSquaredTo(c) > 2) Nav.goTo(c);   // end next to it, so it can rebuild
            return;
        }
        if (G.rc.isActionReady() && G.rc.canAttack(l)) {
            G.rc.attack(l, ringSec);
            Jobs.progress();
            G.why("ring", c, "painted " + l.x + "," + l.y);
            l = ringNext(c);
            if (l == null) return;
        } else G.why("ring", c, "going to " + l.x + "," + l.y);
        if (G.here.distanceSquaredTo(l) > 2) Nav.goTo(l);
    }

    // ---------------- patterns ----------------
    static MapLocation pNext;
    static boolean pNextSec;
    static int pMarked, pMismatch, pEnemy, pUnknown, pBits;

    /** look at the 5x5 around c: count our marks, tiles whose paint differs from the mark, enemy paint */
    static void patternState(MapLocation c, boolean tower) {
        pNext = null;
        pMarked = pMismatch = pEnemy = pUnknown = pBits = 0;
        int bd = 1 << 30;
        MapLocation h = G.here;
        int w = G.W;
        char[] t = Mem.tile;
        for (int dx = -2; dx <= 2; dx++) {
            int x = c.x + dx;
            if (x < 0 || x >= w) continue;
            for (int dy = -2; dy <= 2; dy++) {
                if (tower && dx == 0 && dy == 0) continue;
                int y = c.y + dy;
                if (y < 0 || y >= G.H) continue;
                int v = t[y * w + x];
                int code = v & 7, mk = (v >> 3) & 3;
                if (code == Mem.UNK) { pUnknown++; continue; }
                if (code == Mem.ENEMY) pEnemy++;
                if (mk == 0) continue;
                pMarked++;
                if (mk == 2) pBits |= 1 << ((dx + 2) * 5 + (dy + 2));
                int want = mk == 2 ? Mem.ALLY_S : Mem.ALLY_P;
                if (code == want || code == Mem.ENEMY) continue;
                pMismatch++;
                MapLocation l = new MapLocation(x, y);
                int d = h.distanceSquaredTo(l);
                if (d < bd) { bd = d; pNext = l; pNextSec = mk == 2; }
            }
        }
    }

    /** paint pNext (moving toward it first if needed) */
    static boolean paintNext() throws GameActionException {
        if (pNext == null) return false;
        if (G.here.distanceSquaredTo(pNext) > 9) Nav.goTo(pNext);
        if (G.rc.isActionReady() && G.rc.getPaint() >= 5 && G.rc.canAttack(pNext)) {
            G.rc.attack(pNext, pNextSec);
            Mem.setCode(pNext, pNextSec ? Mem.ALLY_S : Mem.ALLY_P);
            Jobs.progress();
            return true;
        }
        return false;
    }

    /** lc25dc supply: tiles still to paint at the pattern this soldier works on (999: it cannot finish alone) */
    static MapLocation leftAt;
    static int leftN, leftRound = -100;

    static void noteLeft(MapLocation c, int n) {
        leftAt = c;
        leftN = n;
        leftRound = G.round;
    }

    /** lc25dc supply: the paint in hand finishes the pattern (tiles still wrong x 5, and a reserve to walk on: a tower
     *  stands next to me with 500 once done, a resource pattern does not). lc25db left 2.7 tower patterns a game
     *  (r1-200) that the soldier's paint could finish; those towers stood 27 rounds after the refill trip began. */
    static boolean canFinish(int job, MapLocation t, int paint) {
        if (t == null || leftAt == null || G.round - leftRound > 2 || !t.equals(leftAt)) return false;
        if (paint < 5 * leftN + (job == Plan.SRP ? 20 : 10)) return false;
        G.trig[7]++;
        return true;
    }

    /** are the 24 marks around the ruin exactly one tower type's pattern? */
    static boolean towerMarks() {
        if (pMarked < 24) return false;
        int m = ~(1 << 12), b = pBits & m;
        return b == (Mem.PAT_PAINT & m) || b == (Mem.PAT_MONEY & m) || b == (Mem.PAT_DEF & m);
    }

    static final UnitType[] TOWER_TYPES = {UnitType.LEVEL_ONE_PAINT_TOWER, UnitType.LEVEL_ONE_MONEY_TOWER, UnitType.LEVEL_ONE_DEFENSE_TOWER};

    // v1.3: closest we got to the ruin we are walking to, and when
    static MapLocation reachT;
    static int reachBest, reachR;

    static boolean outOfReach(MapLocation ru, int s) {
        int d = G.here.distanceSquaredTo(ru);
        if (!ru.equals(reachT)) { reachT = ru; reachBest = d; reachR = G.round; return false; }
        if (d < reachBest) { reachBest = d; reachR = G.round; return false; }
        // lc25be: the pathing went round with both hands (an event): give up now, without waiting for the timer
        boolean noWay = Nav.unreachable && Nav.dest != null && G.cheb(Nav.dest, ru) <= 2;
        if (!noWay && G.round - reachR <= Plan.REACH_STALL + G.cheb(G.here, ru) / 2) return false;   // lc25bd: by distance
        if (s >= 0) { Mem.blockedUntil[s] = G.round + Plan.TOWER_BLOCK; Mem.blockDirty[s] = false; }
        G.trig[1]++;
        Jobs.set(Plan.EXPLORE, null, "ruin out of reach");
        return true;
    }

    static void buildTower(MapLocation ru) throws GameActionException {
        patternState(ru, true);
        int s = Mem.slotAt(ru);
        if (pEnemy == 0 && pUnknown == 0) Mem.setDirty(s, 0, G.round);
        else if (pEnemy > 0) Mem.setDirty(s, 1, G.round);   // v1.12 towers: post it now, a mopper comes while I paint the rest
        boolean badMarks = pMarked > 0 && pUnknown == 0 && !towerMarks();
        if (pMarked == 0 || badMarks) {
            if (G.here.distanceSquaredTo(ru) > 2) {
                if (outOfReach(ru, s)) return;
                Nav.goTo(ru);
            }
            // lc25az: marking needs r^2 2 (BUILD_TOWER_RADIUS_SQUARED), so pick the type only there. towerType's danger
            // check reads the 69 tiles around the ruin: walking to mark cost about 2000 more than lc25ad and 14.3% of
            // those turns ran over the limit against Kragle (lc25ad 3.1%). Same decisions, fewer bytecodes.
            UnitType tt = G.here.distanceSquaredTo(ru) <= 2
                    ? Plan.towerType(G.rc.getNumberTowers(), ru) : null;
            if (tt != null && G.rc.canMarkTowerPattern(tt, ru)) {
                G.rc.markTowerPattern(tt, ru);
                Jobs.progress();
                G.why("tower", ru, (badMarks ? "re-marked " : "marked ") + G.tname(tt) + Mem.typeCode(tt));
                if (badMarks) G.trig[0]++;
            } else G.why("tower", ru, badMarks ? "going to re-mark" : "going to mark");
            if (Clock.getBytecodesLeft() > 2500) Micro.paintAny();   // lc25bf: an unguarded paint scan (~1.2k) after a walk ran turns over
            return;
        }
        if (pMismatch > 0) {
            paintNext();
            noteLeft(ru, pEnemy == 0 ? pMismatch : 999);
            G.why("tower", ru, "paint " + pMismatch + " left" + (pEnemy > 0 ? ", enemy " + pEnemy : ""));
            return;
        }
        if (pEnemy > 0) {
            if (G.round - Jobs.lastProgress > Plan.DIRTY_WAIT) {
                // post it for moppers and leave
                Mem.setDirty(s, 1, G.round);
                if (s >= 0) { Mem.blockedUntil[s] = G.round + Plan.DIRTY_BLOCK; Mem.blockDirty[s] = true; }
                Jobs.set(Plan.EXPLORE, null, "ruin blocked by enemy paint, posted");
                return;
            }
            G.why("tower", ru, "enemy paint " + pEnemy + " blocks");
            if (G.here.distanceSquaredTo(ru) > 8) Nav.goTo(ru);
            else Unit.settle(ru, 8);   // lc25ca: waiting for a mopper: out of the way of the one coming to clean
            if (Clock.getBytecodesLeft() > 2500) Micro.paintAny();   // lc25bf: an unguarded paint scan (~1.2k) after a walk ran turns over
            return;
        }
        if (G.here.distanceSquaredTo(ru) > 2) Nav.goTo(ru);
        for (UnitType tt : TOWER_TYPES) {
            if (G.rc.canCompleteTowerPattern(tt, ru)) {
                G.rc.completeTowerPattern(tt, ru);
                if (s >= 0) Mem.setRuin(s, 1, Mem.typeCode(tt), 500, G.round + 1);
                // v1.10 opening: the new tower holds 500 and stands next to me; top up there before walking off
                if (G.rc.getPaint() < Plan.refillHi(G.type)) Jobs.set(Plan.REFILL, ru, "built " + G.tname(tt) + Mem.typeCode(tt) + ", top up");
                else Jobs.set(Plan.EXPLORE, null, "built " + G.tname(tt) + Mem.typeCode(tt));
                return;
            }
        }
        if (G.rc.getMoney() < 1000) {
            Jobs.progress();
            noteLeft(ru, 0);   // lc25dd: a finished pattern needs no paint, only chips: no refill trip from here
            G.why("tower", ru, "wait chips " + G.rc.getMoney());
            if (G.here.distanceSquaredTo(ru) <= 2) Unit.settle(ru, 2);   // lc25ca: completing needs r2 2
        }
        else G.why("tower", ru, "pattern not accepted" + (G.DEV ? whyNot(ru) : ""));
        if (Clock.getBytecodesLeft() > 2500) Micro.paintAny();   // lc25bf: an unguarded paint scan (~1.2k) after a walk ran turns over
    }

    /** DEV: why completeTowerPattern refuses (fresh sensing, not memory) */
    static String whyNot(MapLocation ru) throws GameActionException {
        int bad = 0, unmarked = 0, unseen = 0;
        for (int dx = -2; dx <= 2; dx++) {
            for (int dy = -2; dy <= 2; dy++) {
                if (dx == 0 && dy == 0) continue;
                MapLocation l = new MapLocation(ru.x + dx, ru.y + dy);
                if (!G.rc.canSenseLocation(l)) { unseen++; continue; }
                MapInfo mi = G.rc.senseMapInfo(l);
                PaintType mk = mi.getMark(), p = mi.getPaint();
                if (mk == PaintType.EMPTY) { unmarked++; continue; }
                if (mk != p) bad++;
            }
        }
        return " bad " + bad + " unmarked " + unmarked + " unseen " + unseen + " towers " + G.rc.getNumberTowers() + " d2 " + G.here.distanceSquaredTo(ru);
    }

    /** DEV: why completeResourcePattern refuses (fresh sensing, not memory) */
    static String srpWhyNot(MapLocation c) throws GameActionException {
        int bad = 0, unseen = 0, enemy = 0, memBad = 0;
        for (int dx = -2; dx <= 2; dx++) {
            for (int dy = -2; dy <= 2; dy++) {
                MapLocation l = new MapLocation(c.x + dx, c.y + dy);
                if (!G.rc.canSenseLocation(l)) { unseen++; continue; }
                PaintType p = G.rc.senseMapInfo(l).getPaint();
                boolean sec = ((Mem.PAT_SRP >> ((dx + 2) * 5 + (dy + 2))) & 1) != 0;
                PaintType want = sec ? PaintType.ALLY_SECONDARY : PaintType.ALLY_PRIMARY;
                if (p.isEnemy()) enemy++;
                if (p != want) {
                    bad++;
                    int code = Mem.code(l.x, l.y);
                    if (code == (sec ? Mem.ALLY_S : Mem.ALLY_P)) memBad++;
                }
            }
        }
        return " bad " + bad + " (memory thinks ok " + memBad + ") enemy " + enemy + " unseen " + unseen + " d2 " + G.here.distanceSquaredTo(c);
    }

    // ---------------- SRP ----------------
    static int srpKey(MapLocation c) {
        return c.y * G.W + c.x;
    }

    static void skipSrp(MapLocation c, int rounds) {
        if (c == null || srpSkip == null) return;
        int k = srpKey(c);
        if (k >= 0 && k < srpSkip.length) srpSkip[k] = (char) Math.min(65535, G.round + rounds);
    }

    // v1.13 economy module (second version, lc25ag): every empty tile a soldier paints gets the colour of the 4-grid
    // pattern (Mem.LAT), so our ground is ready-made patterns and a site costs a walk and 200 chips, no marks
    // (25 paint each) and no repainting. lc25ae/af placed centres freely and repainted our own tiles: patterns 23 -> 43-53
    // in 12 long champion games, but soldiers painted 9 points fewer empty tiles at r60-150 and coverage at r150 fell
    // 31.0 -> 25.9. Sites stay on the grid, 5+ from every ruin (rings whole), best = steps + tiles still wrong.
    static int[] nearRuins = new int[16];      // ruin slots near me that keep their zone
    static int nNearRuins;
    static int[] nearOwn = new int[16];        // lc25db: our towers near me (an off-grid pattern keeps off their 5x5)
    static int nNearOwn;
    static int[] SRP_ROW;                       // [dy+2]: bit dx+2 set = secondary colour
    static final int[] POP5 = {0, 1, 1, 2, 1, 2, 2, 3, 1, 2, 2, 3, 2, 3, 3, 4, 1, 2, 2, 3, 2, 3, 3, 4, 2, 3, 3, 4, 3, 4, 4, 5};
    /** lc25da: [oy+4] bit ox+4 set = two patterns whose centres are (ox, oy) apart disagree on a shared tile. Only
     *  offsets 0 or 4 in both axes, and (3, 4) / (4, 3), agree (GameConstants.RESOURCE_PATTERN, worked out offline) */
    static final int[] SRP_CLASH = {108, 254, 511, 511, 238, 511, 511, 254, 108};
    static final long GRIDX = 0x4444444444444444L;   // bits x with x % 4 == 2
    static final int SRP_EVALS = 24;                 // off-grid centres scored per search at most

    /** best pattern centre within 6 of me: score = steps + tiles still to paint. free (lc25da): centres off the 4-grid
     *  too. On the 4-grid our painted ground is a ready pattern (every empty tile is painted in the grid colours), but
     *  77% of the grid centres on our half have a wall or ruin in their 5x5 (lc25cc vs the champion, rounds 100-250):
     *  idle soldiers had a grid site within 6 on 5% of their turns, a free one on 26%. Off-grid centres cost repaints,
     *  so they are searched only when this soldier has no empty tile in sight (its own spread is done; lc25ae/af took
     *  them always and coverage at round 150 fell 31.0 -> 25.9). */
    static MapLocation srpSite(boolean free) throws GameActionException {
        MapLocation h = G.here;
        int w = G.W, hh = G.H;
        if (SRP_ROW == null) {
            SRP_ROW = new int[5];
            for (int dy = -2; dy <= 2; dy++) {
                int m = 0;
                for (int dx = -2; dx <= 2; dx++) if (((Mem.PAT_SRP >> ((dx + 2) * 5 + (dy + 2))) & 1) != 0) m |= 1 << (dx + 2);
                SRP_ROW[dy + 2] = m;
            }
        }
        if (srpSkip == null) {
            if (Clock.getBytecodesLeft() < 6000) return null;
            srpSkip = "\0".repeat(w * hh).toCharArray();
        }
        long[] bBad = Mem.bbBad, bS = Mem.bbS, bP = Mem.bbP;
        int[] row = SRP_ROW;
        nNearRuins = 0;
        nNearOwn = 0;
        for (int s = Mem.nRuin; --s >= 0; ) {
            if (G.cheb(Mem.ruin[s], h) > 10) continue;
            if (srpZone(s)) { if (nNearRuins < 16) nearRuins[nNearRuins++] = s; }
            else if (nNearOwn < 16) nearOwn[nNearOwn++] = s;
        }
        srpBest = null;
        srpBestScore = 1 << 30;
        int x0 = h.x - 6, y0 = h.y - 6;
        int cxs = x0 + ((2 - x0) % 4 + 4) % 4, cys = y0 + ((2 - y0) % 4 + 4) % 4;
        for (int cy = cys; cy <= h.y + 6; cy += 4) {
            if (cy < 2 || cy > hh - 3) continue;
            int dyA = cy > h.y ? cy - h.y : h.y - cy;
            for (int cx = cxs; cx <= h.x + 6; cx += 4) {
                if (cx < 2 || cx > w - 3) continue;
                int dist = cx > h.x ? cx - h.x : h.x - cx;
                if (dyA > dist) dist = dyA;
                if (dist >= srpBestScore) continue;
                int sh = cx - 2, good = 0;
                boolean bad = false;
                for (int d = 5; --d >= 0; ) {
                    int y = cy - 2 + d;
                    if ((((int) (bBad[y] >>> sh)) & 31) != 0) { bad = true; break; }
                    int pat = row[d];
                    good += POP5[((((int) (bS[y] >>> sh)) & pat) | (((int) (bP[y] >>> sh)) & ~pat)) & 31];
                }
                if (bad) continue;
                offer(cx, cy, dist + 25 - good, good, false);
            }
        }
        if (!free || srpBestScore <= 3) return srpBest;
        // lc25da: off-grid pass, rows nearest first (0, 1, -1, 2, -2, ...) and columns nearest first, so the
        // distance bound cuts the search short
        int evals = 0;
        rows:
        for (int k = 0; k <= 12; k++) {
            int dy = (k & 1) == 1 ? (k + 1) >> 1 : -(k >> 1);
            int ady = dy < 0 ? -dy : dy;
            if (ady >= srpBestScore) break;
            int cy = h.y + dy;
            if (cy < 2 || cy > hh - 3) continue;
            long b5 = bBad[cy - 2] | bBad[cy - 1] | bBad[cy] | bBad[cy + 1] | bBad[cy + 2];
            long ok = ~(b5 | (b5 >>> 1) | (b5 >>> 2) | (b5 << 1) | (b5 << 2));
            if ((cy & 3) == 2) ok &= ~GRIDX;   // scored above
            int reach = srpBestScore - 1;
            if (reach > 6) reach = 6;
            int xl = h.x - reach, xr = h.x + reach;
            if (xl < 2) xl = 2;
            if (xr > w - 3) xr = w - 3;
            if (xl > xr) continue;
            ok &= (-1L >>> (63 - xr)) & (-1L << xl);
            if (ok == 0) continue;
            for (int j = 0; j <= 2 * reach; j++) {
                int dx = (j & 1) == 1 ? (j + 1) >> 1 : -(j >> 1);
                int adx = dx < 0 ? -dx : dx;
                int dist = adx > ady ? adx : ady;
                if (dist >= srpBestScore) {
                    if (adx >= srpBestScore) break;
                    continue;
                }
                int cx = h.x + dx;
                if (cx < xl || cx > xr || ((ok >>> cx) & 1) == 0) continue;
                if (++evals > SRP_EVALS || Clock.getBytecodesLeft() < 4000) break rows;
                int sh = cx - 2, good = 0;
                for (int d = 5; --d >= 0; ) {
                    int y = cy - 2 + d, pat = row[d];
                    good += POP5[((((int) (bS[y] >>> sh)) & pat) | (((int) (bP[y] >>> sh)) & ~pat)) & 31];
                }
                offer(cx, cy, dist + 25 - good, good, true);
            }
        }
        return srpBest;
    }

    static MapLocation srpBest;
    static int srpBestScore;

    /** keep centre (cx, cy) as the best site if it beats it and passes the slower checks */
    static void offer(int cx, int cy, int score, int good, boolean off) throws GameActionException {
        if (score >= srpBestScore) return;
        MapLocation c = new MapLocation(cx, cy);
        for (int s = nNearRuins; --s >= 0; ) if (G.cheb(Mem.ruin[nearRuins[s]], c) <= 4) return;
        // lc25dm: off the grid too, a site may lie over one of our towers' 5x5 (marked over first, as grid sites are;
        // lc25db kept off-grid sites 5+ from our towers). The champion completes 56% of its patterns with the unit
        // within 3 of its own tower and never rebuilds; our own-unit breaks fell after lc25db's clash checks.
        // lc25dn: but not over a money tower's ring, except at the offsets that agree with it (RING_OK): money towers
        // are the ones we rebuild (176 of 184). lc25dm lost 5 of 75 Kragle games (f25) that lc25dl won; on those maps
        // its off-grid patterns broke money rings 1.8 times a game and rebuilds fell 2.6 -> 1.0 (r101-200)
        if (off) for (int s = nNearOwn; --s >= 0; ) {
            int k = nearOwn[s];
            if (Mem.ttype[k] == 1 && !ringOk(k, c)) return;
        }
        if (srpSkip[cy * G.W + cx] > G.round) return;
        // lc25db: marks of another pattern in the 5x5 that disagree with this one; on the grid the marks of a tower
        // ring of ours may be marked over (buildSrp tells them apart), off the grid nothing
        if (markClash(cx, cy) && !nearOwnRing(c)) return;   // lc25dm: off the grid as on it
        if (!frontOk(c)) return;
        if (good == 25 && G.rc.canSenseLocation(c) && G.rc.senseMapInfo(c).isResourcePatternCenter()) {
            Mem.bbC[cy] |= 1L << cx;
            skipSrp(c, Plan.SRP_RECHECK);
            return;
        }
        if (clashes(c)) return;
        srpBestScore = score;
        srpBest = c;
    }

    /** lc25db: a remembered mark in the 5x5 around (cx, cy) disagrees with the resource pattern there */
    static boolean markClash(int cx, int cy) {
        long[] ms = Mem.bbMS, mp = Mem.bbMP;
        int[] row = SRP_ROW;
        int sh = cx - 2;
        for (int d = 5; --d >= 0; ) {
            int y = cy - 2 + d, pat = row[d];
            if ((((((int) (ms[y] >>> sh)) & ~pat) | (((int) (mp[y] >>> sh)) & pat)) & 31) != 0) return true;
        }
        return false;
    }

    /** lc25dn (from lc25dj): [tower type 0 paint, 1 money, 2 defense][oy + 4], bit ox + 4: a resource pattern centred at
     *  (ox, oy) from the tower agrees with the tower pattern on every shared tile (GameConstants, worked out offline) */
    static final int[][] RING_OK = {{257, 0, 0, 0, 0, 0, 0, 0, 257}, {68, 130, 257, 0, 0, 0, 257, 130, 68},
            {0, 68, 130, 0, 0, 0, 130, 68, 0}};

    /** lc25dn: a pattern centred at c keeps the ring of our tower in slot s whole (always, if c is 5+ away) */
    static boolean ringOk(int s, MapLocation c) {
        MapLocation tw = Mem.ruin[s];
        int ox = c.x - tw.x + 4, oy = c.y - tw.y + 4;
        if (ox < 0 || oy < 0 || ox > 8 || oy > 8) return true;
        int tt = Mem.ttype[s];
        return tt >= 0 && tt <= 2 && ((RING_OK[tt][oy] >> ox) & 1) != 0;
    }

    static boolean nearOwnRing(MapLocation c) {
        for (int s = nNearOwn; --s >= 0; ) if (G.cheb(Mem.ruin[nearOwn[s]], c) <= 4) return true;
        return false;
    }

    /** lc25db: before the first paint or mark at a site, every tile of ours in sight at a clashing offset that has a
     *  centre's colour is sensed for an active centre: the scan reads centres only on some turns, so a pattern done a
     *  round ago or one this unit never stood next to is in no memory (lc25da BatSignal: a pattern done in round 90
     *  was marked over in round 91 at one tile's offset). About 1500 bytecodes once a site. */
    static MapLocation srpSafeSite;
    static boolean srpSafe(MapLocation c) throws GameActionException {
        if (c.equals(srpSafeSite)) return true;
        int cx = c.x, cy = c.y, hh = G.H;
        long[] cen = ((Mem.PAT_SRP >> 12) & 1) != 0 ? Mem.bbS : Mem.bbP;
        for (int dy = -4; dy <= 4; dy++) {
            int y = cy + dy;
            if (y < 0 || y >= hh) continue;
            long r = cen[y];
            int m = (int) ((cx >= 4 ? r >>> (cx - 4) : r << (4 - cx)) & 511) & SRP_CLASH[dy + 4];
            for (int x = cx - 4; m != 0; x++, m >>>= 1) {
                if ((m & 1) == 0) continue;
                MapLocation l = new MapLocation(x, y);
                if (G.rc.canSenseLocation(l) && G.rc.senseMapInfo(l).isResourcePatternCenter()) {
                    Mem.bbC[y] |= 1L << x;
                    return false;
                }
            }
        }
        srpSafeSite = c;
        return true;
    }

    /** lc25db: tile (x, y) lies in the 5x5 of an active pattern of ours this unit has seen */
    static boolean inActiveSrp(int x, int y) {
        long[] bc = Mem.bbC;
        int y0 = y - 2, y1 = y + 2;
        if (y0 < 0) y0 = 0;
        if (y1 >= G.H) y1 = G.H - 1;
        long m = x >= 2 ? 31L << (x - 2) : 31L >>> (2 - x);
        for (int yy = y0; yy <= y1; yy++) if ((bc[yy] & m) != 0) return true;
        return false;
    }

    /** lc25da: an active pattern of ours (as far as this unit has seen) within 4 of c at an offset whose shared tiles
     *  disagree with c's; one in sight that turns out gone is forgotten */
    static boolean clashes(MapLocation c) throws GameActionException {
        long[] bc = Mem.bbC;
        int cx = c.x, cy = c.y, hh = G.H;
        for (int dy = -4; dy <= 4; dy++) {
            int y = cy + dy;
            if (y < 0 || y >= hh) continue;
            long r = bc[y];
            if (r == 0) continue;
            int m = (int) ((cx >= 4 ? r >>> (cx - 4) : r << (4 - cx)) & 511) & SRP_CLASH[dy + 4];
            if (m == 0) continue;
            for (int ox = -4; ox <= 4; ox++) {
                if (((m >> (ox + 4)) & 1) == 0) continue;
                MapLocation l = new MapLocation(cx + ox, y);
                if (G.rc.canSenseLocation(l) && !G.rc.senseMapInfo(l).isResourcePatternCenter()) {
                    bc[y] &= ~(1L << l.x);
                    continue;
                }
                return true;
            }
        }
        return false;
    }

    /** v1.13 economy: free ruins (we may build there) and enemy towers keep a 5-tile zone free of pattern centres;
     *  the rings of our own towers may go to patterns (4-grid sites on our half: 3.4 per map with every ring kept,
     *  6.9 without our towers' rings), at the price of rebuilds at those towers */
    static boolean srpZone(int s) {
        return Mem.owner[s] != 1;
    }

    static final int[] FRONT_DX = {1, -1, 0, 0, 1, 1, -1, -1}, FRONT_DY = {0, 0, 1, -1, 1, -1, 1, -1};

    /** v1.4: frontline probe, 8 tiles SRP_FRONT away from the center: enemy paint there means the pattern would be
     *  splashed or mopped before its 50 rounds are up */
    static boolean frontOk(MapLocation c) {
        // v1.13b: the whole window, not 8 probes: of the patterns the champion splashed before they paid (lc25af, 24
        // games) 17 of 25 had enemy paint within 5 of the center at completion, of those that lived 50 rounds 4 of 21
        int r = Plan.SRP_FRONT;
        int x0 = c.x - r, x1 = c.x + r, y0 = c.y - r, y1 = c.y + r;
        if (x0 < 0) x0 = 0;
        if (x1 >= G.W) x1 = G.W - 1;
        if (y0 < 0) y0 = 0;
        if (y1 >= G.H) y1 = G.H - 1;
        long mask = ((1L << (x1 - x0 + 1)) - 1) << x0;
        long[] e = Mem.bbE;
        for (int y = y0; y <= y1; y++) if ((e[y] & mask) != 0) return false;
        return true;
    }

    static void buildSrp(MapLocation c) throws GameActionException {
        if (G.rc.canSenseLocation(c) && G.rc.senseMapInfo(c).isResourcePatternCenter()) {
            Mem.bbC[c.y] |= 1L << c.x;
            skipSrp(c, Plan.SRP_RECHECK);
            Jobs.set(Plan.EXPLORE, null, "srp active");
            return;
        }
        if ((G.round + G.id) % 4 == 0) {
            for (int s = Mem.nRuin; --s >= 0; ) {
                int d = G.cheb(Mem.ruin[s], c);
                if (d <= 2 || (d <= 4 && srpZone(s))) { skipSrp(c, 400); Jobs.set(Plan.EXPLORE, null, "srp overlaps a ruin"); return; }
            }
        }
        // v1.13: no marks; the 4-grid colouring says what each tile wants
        int w = G.W;
        char[] t = Mem.tile;
        MapLocation next = null;
        boolean nextSec = false;
        int bd = 1 << 30, wrong = 0, enemy = 0, unk = 0, marked = 0;
        boolean clash = false, foreign = false;
        // lc25db: our towers whose 5x5 overlaps the site: their ring marks may be marked over, any other mark that
        // disagrees belongs to another pattern (lc25da marked over those too)
        MapLocation o1 = null, o2 = null;
        for (int s = Mem.nRuin; --s >= 0; ) {
            if (Mem.owner[s] != 1 || G.cheb(Mem.ruin[s], c) > 4) continue;
            if (o1 == null) o1 = Mem.ruin[s];
            else o2 = Mem.ruin[s];
        }
        for (int dx = -2; dx <= 2; dx++) {
            int x = c.x + dx;
            for (int dy = -2; dy <= 2; dy++) {
                int y = c.y + dy;
                int v = t[y * w + x], code = v & 7, mk = (v >> 3) & 3;
                if (mk != 0) {
                    if ((mk == 2) != (((Mem.PAT_SRP >> ((dx + 2) * 5 + (dy + 2))) & 1) != 0)) {
                        clash = true;
                        if ((o1 == null || Math.abs(x - o1.x) > 2 || Math.abs(y - o1.y) > 2)
                                && (o2 == null || Math.abs(x - o2.x) > 2 || Math.abs(y - o2.y) > 2)) foreign = true;
                    } else marked++;
                }
                if (code == Mem.UNK) { unk++; continue; }
                if (code == Mem.ENEMY) { enemy++; continue; }
                if (code == Mem.WALL || code == Mem.RUIN) { skipSrp(c, 400); Jobs.set(Plan.EXPLORE, null, "srp blocked"); return; }
                boolean sec = ((Mem.PAT_SRP >> ((dx + 2) * 5 + (dy + 2))) & 1) != 0;
                if (code == (sec ? Mem.ALLY_S : Mem.ALLY_P)) continue;
                wrong++;
                MapLocation l = new MapLocation(x, y);
                int d = G.here.distanceSquaredTo(l);
                if (d < bd) { bd = d; next = l; nextSec = sec; }
            }
        }
        if (enemy > 0) { skipSrp(c, 100); Jobs.set(Plan.EXPLORE, null, "srp has enemy paint"); return; }
        if (foreign) { skipSrp(c, Plan.SRP_SKIP); Jobs.set(Plan.EXPLORE, null, "srp marks of another pattern"); return; }
        // lc25da: repainting must not break an active pattern of ours that shares tiles at a clashing offset (one
        // seen since the site was picked); lc25db: sensed once a site, and before marks too
        if ((wrong > 0 || clash) && (!srpSafe(c) || clashes(c))) { skipSrp(c, Plan.SRP_SKIP); Jobs.set(Plan.EXPLORE, null, "srp clashes with a pattern"); return; }
        if (!clash && marked < 25) {
            // v1.13b: over one of our towers' 5x5 the unmarked ring tiles get painted back by ring repair and the home
            // ring job: mark it too
            for (int s = Mem.nRuin; --s >= 0; ) if (Mem.owner[s] == 1 && G.cheb(Mem.ruin[s], c) <= 4) { clash = true; break; }
        }
        // over a tower ring the old tower marks would have every passing soldier paint the ring back (the rulebook's
        // ping-pong): mark the pattern over them first (25 paint), ring repair leaves pattern-marked tiles alone
        if (clash) {
            if (G.here.distanceSquaredTo(c) > 2) Nav.goTo(c);
            if (G.rc.canMarkResourcePattern(c)) {
                G.rc.markResourcePattern(c);
                Jobs.progress();
                G.why("srp", c, "marked over a ring");
            } else G.why("srp", c, "going to mark");
            return;
        }
        if (wrong > 0) {
            if (bd > 9) Nav.goTo(next);
            if (G.rc.isActionReady() && G.rc.getPaint() >= 5 && G.rc.canAttack(next)) {
                G.rc.attack(next, nextSec);
                Mem.setCode(next, nextSec ? Mem.ALLY_S : Mem.ALLY_P);
                Jobs.progress();
            }
            noteLeft(c, wrong);
            G.why("srp", c, "paint " + wrong + " left");
            return;
        }
        if (unk > 0 || G.here.distanceSquaredTo(c) > 8) Nav.goTo(c);
        if (G.rc.canCompleteResourcePattern(c)) {
            G.rc.completeResourcePattern(c);
            Mem.bbC[c.y] |= 1L << c.x;
            skipSrp(c, Plan.SRP_RECHECK);
            Jobs.set(Plan.EXPLORE, null, "srp done " + c.x + "," + c.y);
            return;
        }
        if (G.rc.getMoney() >= 200 && G.here.distanceSquaredTo(c) > 2) Nav.goTo(c);
        G.why("srp", c, G.rc.getMoney() < 200 ? "wait chips" : "not accepted" + (G.DEV ? srpWhyNot(c) : ""));
        if (G.rc.getMoney() < 200) Jobs.progress();
    }
}
