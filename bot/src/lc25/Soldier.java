package lc25;

import battlecode.common.*;

/** Soldier execution: does whatever job Jobs gave it (build a tower, build a resource pattern, hit a tower,
 *  paint, explore, refill). Choosing the job is not done here. */
public class Soldier {
    // SRP sites we gave up on or finished: center index -> round until we skip it
    static int[] srpSkip;

    static void turn() throws GameActionException {
        Unit.start("SOL");
        if (srpSkip == null) srpSkip = new int[G.W * G.H / 16 + 64];
        Jobs.pick();
        G.prof();
        // combined test: a new soldier's first turn ran over the limit 55-62% of the time with the economy module
        // (lc25ad 14%); the rest of the turn then ran a round later on stale sensing. Skip the job instead.
        if (G.round == G.spawnRound && Clock.getBytecodesLeft() < 3800) { G.why("wait", null, "spawn turn short of bytecodes"); return; }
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
        int[] t = Mem.tile;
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
        if (s >= 0) Mem.blockedUntil[s] = G.round + Plan.TOWER_BLOCK;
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
                    ? Plan.towerType(G.rc.getNumberTowers(), Mem.countTowers(1, 1), Mem.countTowers(1, 0), ru) : null;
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
            G.why("tower", ru, "paint " + pMismatch + " left" + (pEnemy > 0 ? ", enemy " + pEnemy : ""));
            return;
        }
        if (pEnemy > 0) {
            if (G.round - Jobs.lastProgress > Plan.DIRTY_WAIT) {
                // post it for moppers and leave
                Mem.setDirty(s, 1, G.round);
                if (s >= 0) Mem.blockedUntil[s] = G.round + Plan.DIRTY_BLOCK;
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
        return (c.y / 4) * ((G.W + 3) / 4) + (c.x / 4);
    }

    static void skipSrp(MapLocation c, int rounds) {
        if (c == null || srpSkip == null) return;
        int k = srpKey(c);
        if (k >= 0 && k < srpSkip.length) srpSkip[k] = G.round + rounds;
    }

    // v1.13 economy module (second version, lc25ag): every empty tile a soldier paints gets the colour of the 4-grid
    // pattern (Mem.LAT), so our ground is ready-made patterns and a site costs a walk and 200 chips, no marks
    // (25 paint each) and no repainting. lc25ae/af placed centres freely and repainted our own tiles: patterns 23 -> 43-53
    // in 12 long champion games, but soldiers painted 9 points fewer empty tiles at r60-150 and coverage at r150 fell
    // 31.0 -> 25.9. Sites stay on the grid, 5+ from every ruin (rings whole), best = steps + tiles still wrong.
    static int[] nearRuins = new int[16];      // ruin slots near me that keep their zone
    static int nNearRuins;
    static int[] SRP_ROW;                       // [dy+2]: bit dx+2 set = secondary colour
    static final int[] POP5 = {0, 1, 1, 2, 1, 2, 2, 3, 1, 2, 2, 3, 2, 3, 3, 4, 1, 2, 2, 3, 2, 3, 3, 4, 2, 3, 3, 4, 3, 4, 4, 5};

    static MapLocation srpSite() throws GameActionException {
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
        long[] bBad = Mem.bbBad, bS = Mem.bbS, bP = Mem.bbP;
        int[] row = SRP_ROW;
        nNearRuins = 0;
        for (int s = Mem.nRuin; --s >= 0 && nNearRuins < 16; ) if (srpZone(s) && G.cheb(Mem.ruin[s], h) <= 10) nearRuins[nNearRuins++] = s;
        MapLocation best = null;
        int bestScore = 1 << 30;
        int x0 = h.x - 6, y0 = h.y - 6;
        int cxs = x0 + ((2 - x0) % 4 + 4) % 4, cys = y0 + ((2 - y0) % 4 + 4) % 4;
        for (int cy = cys; cy <= h.y + 6; cy += 4) {
            if (cy < 2 || cy > hh - 3) continue;
            int dyA = cy > h.y ? cy - h.y : h.y - cy;
            for (int cx = cxs; cx <= h.x + 6; cx += 4) {
                if (cx < 2 || cx > w - 3) continue;
                int dist = cx > h.x ? cx - h.x : h.x - cx;
                if (dyA > dist) dist = dyA;
                if (dist >= bestScore) continue;
                int sh = cx - 2, good = 0;
                boolean bad = false;
                for (int d = 5; --d >= 0; ) {
                    int y = cy - 2 + d;
                    if ((((int) (bBad[y] >>> sh)) & 31) != 0) { bad = true; break; }
                    int pat = row[d];
                    good += POP5[((((int) (bS[y] >>> sh)) & pat) | (((int) (bP[y] >>> sh)) & ~pat)) & 31];
                }
                if (bad) continue;
                int score = dist + 25 - good;
                if (score >= bestScore) continue;
                MapLocation c = new MapLocation(cx, cy);
                boolean near = false;
                for (int s = nNearRuins; --s >= 0; ) if (G.cheb(Mem.ruin[nearRuins[s]], c) <= 4) { near = true; break; }
                if (near) continue;
                int key = srpKey(c);
                if (key < srpSkip.length && srpSkip[key] > G.round) continue;
                if (!frontOk(c)) continue;
                if (good == 25 && G.rc.canSenseLocation(c) && G.rc.senseMapInfo(c).isResourcePatternCenter()) { skipSrp(c, Plan.SRP_RECHECK); continue; }
                bestScore = score;
                best = c;
            }
        }
        return best;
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
        int[] t = Mem.tile;
        MapLocation next = null;
        boolean nextSec = false;
        int bd = 1 << 30, wrong = 0, enemy = 0, unk = 0, marked = 0;
        boolean clash = false;
        for (int dx = -2; dx <= 2; dx++) {
            int x = c.x + dx;
            for (int dy = -2; dy <= 2; dy++) {
                int y = c.y + dy;
                int v = t[y * w + x], code = v & 7, mk = (v >> 3) & 3;
                if (mk != 0) {
                    if ((mk == 2) != (((Mem.PAT_SRP >> ((dx + 2) * 5 + (dy + 2))) & 1) != 0)) clash = true;
                    else marked++;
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
            G.why("srp", c, "paint " + wrong + " left");
            return;
        }
        if (unk > 0 || G.here.distanceSquaredTo(c) > 8) Nav.goTo(c);
        if (G.rc.canCompleteResourcePattern(c)) {
            G.rc.completeResourcePattern(c);
            skipSrp(c, Plan.SRP_RECHECK);
            Jobs.set(Plan.EXPLORE, null, "srp done " + c.x + "," + c.y);
            return;
        }
        if (G.rc.getMoney() >= 200 && G.here.distanceSquaredTo(c) > 2) Nav.goTo(c);
        G.why("srp", c, G.rc.getMoney() < 200 ? "wait chips" : "not accepted" + (G.DEV ? srpWhyNot(c) : ""));
        if (G.rc.getMoney() < 200) Jobs.progress();
    }
}
