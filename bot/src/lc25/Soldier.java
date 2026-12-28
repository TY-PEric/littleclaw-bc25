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
        if (Jobs.job != Plan.REFILL && Jobs.job != Plan.ATTACK) {   // ne01
            boolean atWork = (Jobs.job == Plan.TOWER || Jobs.job == Plan.SRP || Jobs.job == Plan.RING)
                    && Jobs.tgt != null && G.cheb(G.here, Jobs.tgt) <= 5;
            if (!atWork || G.rc.getPaint() < 100) Unit.topUp(true);
        }
        MapLocation t = Jobs.tgt;
        switch (Jobs.job) {
            case Plan.REFILL:
                if (!Unit.refill(t)) Jobs.set(Plan.EXPLORE, null, "tower gone");
                else if (G.here.distanceSquaredTo(t) <= 2) Unit.settle(t, 2);   // lc25ca: waiting at the tower: the least crowded side
                if (Jobs.rbWait > 0 && fixRing(t)) { G.trig[1]++; Jobs.rbWait = 1; }   // v1.9 supply, step 2: keep waiting while fixing
                if (Clock.getBytecodesLeft() > 3000) Micro.paintAny();   // lc25
                break;
            case Plan.TOWER: buildTower(t); break;
            case Plan.RING: ring(t); break;
            case Plan.KEEP: Keep.turn(t); break;
            case Plan.SRP: buildSrp(t); break;
            case Plan.ATTACK: Micro.soldierHitTower(t); break;
            case Plan.PAINT:
                if (Clock.getBytecodesLeft() > 5500) Micro.paintAny();   // lc25
                if (G.here.distanceSquaredTo(t) > 2) Nav.goTo(t);
                if (Clock.getBytecodesLeft() > 3000) Micro.paintAny();   // lc25
                break;
            default:
                if (Clock.getBytecodesLeft() > 5500) Micro.paintAny();   // lc25
                Nav.goTo(t);
                if (Clock.getBytecodesLeft() > 3000) Micro.paintAny();   // lc25
                break;
        }
        if (Jobs.job != Plan.REFILL && Clock.getBytecodesLeft() > 1500) Unit.topUp(false);   // ne01
        Unit.standOff();   // lc25dq health check 3
        G.prof();
        Comms.unitReport();
    }

    /** v1.9 supply, step 2: waiting next to a dry tower for it to rebuild, paint one tile of its ring that has the
     *  wrong ally colour or no paint (enemy paint needs a mopper); returns true if it painted */
    static boolean fixRing(MapLocation c) throws GameActionException {
        if (c == null || !G.rc.isActionReady() || !Pat.inside(c)) return false;
        int s = Mem.slotAt(c);
        if (s < 0) return false;
        int b = ringBit(c, Pat.OF[Mem.ttype[s]], true);
        if (b == 0 || !put(c.x, c.y, b)) return false;
        G.why("refill", c, "fix ring");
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
            Mem.ringSite = ringBit(r.location, Pat.MONEY, false) != 0 && !ringEnemy
                    && (Pat.wrong & Pat.srpTiles(r.location.x, r.location.y)) == 0 ? r.location : null;   // lc25eo: not one that stays wrong under a pattern
            return;
        }
        if (Mem.ringSite != null && G.rc.canSenseLocation(Mem.ringSite)) Mem.ringSite = null;
    }

    static boolean ringEnemy;

    /** the nearest tile of the ring of our tower at c that has the wrong colour or none, as a window bit (0: none); not the
     *  tiles of our resource patterns (their centres are marked). reach: only tiles I can paint from here. ringEnemy:
     *  some ring tile has enemy paint */
    static int ringBit(MapLocation c, int pat, boolean reach) {
        ringEnemy = false;
        if (!Pat.inside(c)) return 0;
        Pat.look(c.x, c.y, pat, Pat.RING);
        ringEnemy = Pat.en != 0;
        int m = Pat.wrong & ~Pat.srpTiles(c.x, c.y), ox = c.x - G.here.x, oy = c.y - G.here.y;
        if (reach) m &= Pat.disc(Pat.HW9, 3, ox, oy);
        return Pat.nearest(m, -ox, -oy);
    }

    static void ring(MapLocation c) throws GameActionException {
        int b = ringBit(c, Pat.MONEY, false);
        if (b == 0 || ringEnemy) {
            Mem.ringSite = null;
            Jobs.set(Plan.EXPLORE, null, ringEnemy ? "ring has enemy paint" : "ring done");
            if (G.here.distanceSquaredTo(c) > 2) Nav.goTo(c);   // end next to it, so it can rebuild
            return;
        }
        if (G.rc.isActionReady() && put(c.x, c.y, b)) {
            G.why("ring", c, "painted");
            b = ringBit(c, Pat.MONEY, false);
            if (b == 0) return;
        } else G.why("ring", c, "going");
        int k = Integer.numberOfTrailingZeros(b);
        MapLocation l = new MapLocation(c.x + k % 5 - 2, c.y + k / 5 - 2);
        if (G.here.distanceSquaredTo(l) > 2) Nav.goTo(l);
    }

    // ---------------- patterns ----------------
    /** lc25el: paint a pattern on the walk: every turn the tile ahead on the 5x5's border, then the step onto it, so
     *  the unit ends every turn on our paint (no loss) and its sight goes round. The champion moved in 98-99% of
     *  the turns it painted at a free ruin and saw 236 new tiles a game that way before round 60 and 191 in rounds
     *  61-200; we stood still in 87% of ours and saw 59 and 71. inner: keep to the inner tiles (completing a tower needs
     *  r2 2, marking a resource pattern's centre too). Pat.look first. Returns true if it painted. */
    static int orbit = 1;   // 1: counter-clockwise

    static boolean paintRound(MapLocation ru, boolean inner) throws GameActionException {
        int rx = ru.x, ry = ru.y;
        if (G.cheb(G.here, ru) > 3 && Clock.getBytecodesLeft() > 2000) Nav.goTo(ru);   // lc25
        int ox = G.here.x - rx, oy = G.here.y - ry, step = -1, bit = 0;
        boolean canP = G.rc.isActionReady() && G.rc.getPaint() >= 5, did = false;
        if (G.rc.isMovementReady() && ox >= -3 && ox <= 3 && oy >= -3 && oy <= 3) {
            boolean in5 = ox >= -2 && ox <= 2 && oy >= -2 && oy <= 2;
            int bs = in5 ? 1 : -99, way = 0;
            for (int d = 8; --d >= 0; ) {
                int nx = ox + Nav.DX[d], ny = oy + Nav.DY[d];
                if (nx < -2 || nx > 2 || ny < -2 || ny > 2 || !G.rc.canMove(Nav.DIR[d])) continue;
                int b = 1 << ((ny + 2) * 5 + nx + 2), rot = ox * ny - oy * nx;
                int s = (Pat.en & b) != 0 ? -12 : ((Pat.wrong & b) != 0 && !canP ? -3 : 0);
                if (orbit < 0) rot = -rot;
                s += rot > 0 ? 8 : (rot < 0 ? -2 : 0);
                if ((nx == 2 || nx == -2 || ny == 2 || ny == -2) != inner) s += 3;
                if (s > bs) { bs = s; step = d; bit = b; way = rot; }
            }
            if (in5 && step >= 0 && way < 0) orbit = -orbit;   // the way is blocked: go round the other way
            if (!in5 && step < 0 && Clock.getBytecodesLeft() > 2000) {   // lc25
                Nav.goTo(ru);
                ox = G.here.x - rx;
                oy = G.here.y - ry;
            }
        }
        // With enemy paint ahead on the border, going back scored no better than standing: lc25em stood there for 40 turns with
        // tiles left to paint, once a game, and then shut the ruin for 120 rounds. No open tile in reach of here nor of the
        // step's end: straight to the nearest one
        if (canP && Pat.wrong != 0 && (Pat.wrong & Pat.disc(Pat.HW9, 3, -ox, -oy)) == 0
                && (step < 0 || (Pat.wrong & Pat.disc(Pat.HW9, 3, -ox - Nav.DX[step], -oy - Nav.DY[step])) == 0)   // lc25
                && Clock.getBytecodesLeft() > 2000) {
            int k = Integer.numberOfTrailingZeros(Pat.nearest(Pat.wrong, ox, oy));
            Nav.goTo(new MapLocation(rx + k % 5 - 2, ry + k / 5 - 2));
            step = -1;
            ox = G.here.x - rx;
            oy = G.here.y - ry;
        }
        // lc25em: the first tile tells the type (Pat.first)
        if (canP && step >= 0 && (Pat.wrong & bit) != 0 && (Pat.first == 0 || (Pat.first & bit) != 0) && put(rx, ry, bit)) { canP = false; did = true; }
        if (canP && paintNear(ru, ox + (step < 0 ? 0 : Nav.DX[step]), oy + (step < 0 ? 0 : Nav.DY[step]))) { canP = false; did = true; }
        if (step >= 0) Nav.move(Nav.DIR[step]);
        if (canP && paintNear(ru, G.here.x - rx, G.here.y - ry)) did = true;
        return did;
    }

    /** paint the wrong tile of the 5x5 nearest to offset (px, py) from its centre among those in reach now */
    static boolean paintNear(MapLocation ru, int px, int py) throws GameActionException {
        int m = Pat.wrong & Pat.disc(Pat.HW9, 3, ru.x - G.here.x, ru.y - G.here.y);
        if ((m & Pat.first) != 0) m &= Pat.first;
        return m != 0 && put(ru.x, ru.y, Pat.nearest(m, px, py));
    }

    /** paint one tile of the pattern last looked at (Pat.look), given as its window bit */
    static boolean dab(int rx, int ry, int bit) throws GameActionException {
        if (Clock.getBytecodesLeft() < 250) return false;   // lc25
        int k = Integer.numberOfTrailingZeros(bit), x = rx + k % 5 - 2, y = ry + k / 5 - 2;
        MapLocation l = new MapLocation(x, y);
        if (!G.rc.canAttack(l)) return false;
        boolean sec = (Pat.sec & bit) != 0;
        G.rc.attack(l, sec);
        Mem.setCode(x, y, sec ? Mem.ALLY_S : Mem.ALLY_P);
        Pat.wrong &= ~bit;
        return true;
    }

    /** the same at the pattern of my job: it counts as progress */
    static boolean put(int rx, int ry, int bit) throws GameActionException {
        if (!dab(rx, ry, bit)) return false;
        Jobs.progress();
        return true;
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

    /** lc25el: no paid marking: within reach of the 5x5 (5 steps) the type is settled (Pat.typeFor: what our paint there
     *  says, else my choice) and the first tile goes down; the walk round the ruin paints the rest */
    static void buildTower(MapLocation ru) throws GameActionException {
        int s = Mem.slotAt(ru), d0 = G.cheb(G.here, ru);
        if (s < 0 || !Pat.inside(ru)) {   // ne01
            if (s >= 0) { Mem.blockedUntil[s] = G.round + Plan.TOWER_BLOCK; Mem.blockDirty[s] = false; }
            Jobs.set(Plan.EXPLORE, null, "ruin at edge");
            return;
        }
        if (d0 > 5) {
            if (outOfReach(ru, s)) return;
            Nav.goTo(ru);
            G.why("tower", ru, "going");
            if (G.cheb(G.here, ru) > 5 || !G.rc.isActionReady()) {
                if (Clock.getBytecodesLeft() > 3000) Micro.paintAny();   // lc25
                return;
            }
        }
        int tt = Pat.typeFor(s, ru);
        Pat.look(ru.x, ru.y, Pat.OF[tt], Pat.RING);
        if ((Pat.win(Mem.bbS, ru.x - 2, ru.y) & Pat.ONLY[tt]) == 0) Pat.first = Pat.ONLY[tt];
        int enemy = Integer.bitCount(Pat.en);
        if (enemy == 0 && Pat.unk == 0) Mem.setDirty(s, 0, G.round);
        else if (enemy > 0) Mem.setDirty(s, 1, G.round);   // v1.12 towers: post it now, a mopper comes while I paint the rest
        // lc25em: tiles an active resource pattern of ours wants in the other colour: last, and only once the chips are there
        int held = Pat.wrong & Pat.held(ru.x, ru.y, Pat.OF[tt]);
        if (held != 0 && Pat.wrong == held && G.rc.getMoney() >= 1000) held = 0;
        Pat.wrong &= ~held;
        if (Pat.wrong != 0) {
            int left = Integer.bitCount(Pat.wrong);
            if (!paintRound(ru, left <= 2) && G.here.distanceSquaredTo(ru) > 8 && outOfReach(ru, s)) return;
            left = Integer.bitCount(Pat.wrong | held);
            noteLeft(ru, enemy == 0 ? left : 999);
            G.why("tower", ru, "paint " + left + " left" + (enemy > 0 ? ", enemy " + enemy : "") + (G.DEV ? " t" + tt : ""));
            if (left > 0 || enemy > 0 || Pat.unk != 0) return;   // else complete it this turn
        }
        if (enemy > 0) {
            if (G.round - Jobs.lastProgress > Plan.DIRTY_WAIT) {
                // post it for moppers and leave
                Mem.setDirty(s, 1, G.round);
                if (s >= 0) { Mem.blockedUntil[s] = G.round + Plan.DIRTY_BLOCK; Mem.blockDirty[s] = true; }
                Jobs.set(Plan.EXPLORE, null, "ruin blocked by enemy paint, posted");
                return;
            }
            G.why("tower", ru, "enemy paint " + enemy + " blocks");
            if (G.here.distanceSquaredTo(ru) > 8) Nav.goTo(ru);
            else Unit.settle(ru, 8);   // lc25ca: waiting for a mopper: out of the way of the one coming to clean
            if (Clock.getBytecodesLeft() > 3000) Micro.paintAny();   // lc25
            return;
        }
        if (G.here.distanceSquaredTo(ru) > 2) {
            if (outOfReach(ru, s)) return;
            Nav.goTo(ru);
        }
        for (int k = 0; k < 3; k++) {   // the type I painted first
            UnitType ty = TOWER_TYPES[(tt + k) % 3];
            if (G.rc.canCompleteTowerPattern(ty, ru)) {
                G.rc.completeTowerPattern(ty, ru);
                if (s >= 0) { Mem.setRuin(s, 1, Mem.typeCode(ty), 500, G.round + 1); Mem.tpAt[s] = G.round; }   // ne01
                // v1.10 opening: the new tower holds 500 and stands next to me; top up there before walking off
                if (G.rc.getPaint() < Plan.refillHi(G.type)) Jobs.set(Plan.REFILL, ru, "built " + G.tname(ty) + Mem.typeCode(ty) + ", top up");
                else Jobs.set(Plan.EXPLORE, null, "built " + G.tname(ty) + Mem.typeCode(ty));
                return;
            }
        }
        if (G.rc.getMoney() < 1000) {
            Jobs.progress();
            noteLeft(ru, 0);   // lc25dd: a finished pattern needs no paint, only chips: no refill trip from here
            G.why("tower", ru, "wait chips " + G.rc.getMoney());
            if (G.here.distanceSquaredTo(ru) <= 2) Unit.settle(ru, 2);   // lc25ca: completing needs r2 2
        }
        else G.why("tower", ru, "pattern not accepted, unseen " + Integer.bitCount(Pat.unk) + " towers " + G.rc.getNumberTowers() + " d2 " + G.here.distanceSquaredTo(ru));
        if (Clock.getBytecodesLeft() > 3000) Micro.paintAny();   // lc25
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
    static int[] nearRuins = new int[32];      // ruin slots near me that keep their zone
    static int nNearRuins;
    static int[] nearOwn = new int[32];        // lc25db: our towers near me (an off-grid pattern keeps off their 5x5)
    static int nNearOwn;
    static int[] SRP_ROW;                       // [dy+2]: bit dx+2 set = secondary colour
    static final int[] POP5 = {0, 1, 1, 2, 1, 2, 2, 3, 1, 2, 2, 3, 2, 3, 3, 4, 1, 2, 2, 3, 2, 3, 3, 4, 2, 3, 3, 4, 3, 4, 4, 5};
    // lc25el: a search that found nothing is not run again for SRP_REST rounds unless the unit is 3+ steps away from there
    static int restAt = -100, restX, restY;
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
        if (G.round - restAt < Plan.SRP_REST && h.x - restX < 3 && restX - h.x < 3 && h.y - restY < 3 && restY - h.y < 3) return null;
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
        srpFree = free;
        int R = free ? Plan.SRP_REACH : 6, ro = free ? Plan.SRP_REACH_OFF : 6;
        for (int s = Mem.nRuin; --s >= 0; ) {
            if (G.cheb(Mem.ruin[s], h) > R + 4) continue;
            if (srpZone(s)) { if (nNearRuins < 32) nearRuins[nNearRuins++] = s; }
            else if (nNearOwn < 32) nearOwn[nNearOwn++] = s;
        }
        srpBest = null;
        srpBestScore = 1 << 30;
        int x0 = h.x - R, y0 = h.y - R;
        // lc25el: patterns begun by one of ours first (centre marked, not active): the paint is in already
        long[] bK = Mem.bbK, bC = Mem.bbC;
        long xs = (-1L >>> (63 - Math.min(w - 3, h.x + R))) & (-1L << Math.max(2, x0));
        for (int cy = Math.max(2, y0), y1 = Math.min(hh - 3, h.y + R); cy <= y1; cy++) {
            if (Clock.getBytecodesLeft() < 5000) break;   // lc25
            for (long m = bK[cy] & ~bC[cy] & xs; m != 0; m &= m - 1) {
                int cx = Long.numberOfTrailingZeros(m), good = Pat.good(cx, cy);
                if (good < 0) continue;
                int dx = cx > h.x ? cx - h.x : h.x - cx, dy = cy > h.y ? cy - h.y : h.y - cy;
                offer(cx, cy, (dx > dy ? dx : dy) + 25 - good - Plan.SRP_BEGUN, good, false);
            }
        }
        int cxs = x0 + ((2 - x0) % 4 + 4) % 4, cys = y0 + ((2 - y0) % 4 + 4) % 4;
        for (int cy = cys; cy <= h.y + R; cy += 4) {
            if (Clock.getBytecodesLeft() < 5000) break;   // lc25
            if (cy < 2 || cy > hh - 3) continue;
            int dyA = cy > h.y ? cy - h.y : h.y - cy;
            for (int cx = cxs; cx <= h.x + R; cx += 4) {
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
        if (!free || srpBestScore <= 3) return rest();
        // lc25da: off-grid pass, rows nearest first (0, 1, -1, 2, -2, ...) and columns nearest first, so the
        // distance bound cuts the search short
        int evals = 0;
        rows:
        for (int k = 0; k <= 2 * ro; k++) {
            int dy = (k & 1) == 1 ? (k + 1) >> 1 : -(k >> 1);
            int ady = dy < 0 ? -dy : dy;
            if (ady >= srpBestScore) break;
            int cy = h.y + dy;
            if (cy < 2 || cy > hh - 3) continue;
            long b5 = bBad[cy - 2] | bBad[cy - 1] | bBad[cy] | bBad[cy + 1] | bBad[cy + 2];
            long ok = ~(b5 | (b5 >>> 1) | (b5 >>> 2) | (b5 << 1) | (b5 << 2));
            if ((cy & 3) == 2) ok &= ~GRIDX;   // scored above
            int reach = srpBestScore - 1;
            if (reach > ro) reach = ro;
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
                if (++evals > SRP_EVALS || Clock.getBytecodesLeft() < 4500) break rows;   // lc25
                int sh = cx - 2, good = 0;
                for (int d = 5; --d >= 0; ) {
                    int y = cy - 2 + d, pat = row[d];
                    good += POP5[((((int) (bS[y] >>> sh)) & pat) | (((int) (bP[y] >>> sh)) & ~pat)) & 31];
                }
                offer(cx, cy, dist + 25 - good, good, true);
            }
        }
        return rest();
    }

    static MapLocation rest() {
        if (srpBest == null) { restAt = G.round; restX = G.here.x; restY = G.here.y; }
        return srpBest;
    }

    static boolean srpFree;   // lc25ek: this search is the wide one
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
        // lc25ek build economy: with srpFree they may: before round 200 a money ring was rebuilt 0.4-0.5 times a tower
        // (2.8-3.5 rebuilds a game), and a pattern pays 3 a round to every paint and money tower
        if (off && !srpFree) for (int s = nNearOwn; --s >= 0; ) {
            int k = nearOwn[s];
            if (Mem.ttype[k] == 1 && !ringOk(k, c)) return;
        }
        if (!Keep.clear(c)) return;   // lc25eo
        if (srpSkip[cy * G.W + cx] > G.round || ((Mem.bbC[cy] >>> cx) & 1) != 0 || !frontOk(c)) return;
        // lc25db: another pattern of ours, begun or done, that disagrees with this one on a shared tile. lc25el: by the
        // marks on their centres, which every scan reads
        if (Pat.clash(cx, cy, good)) return;
        if (srpFree) {   // lc25ek: at most SRP_PAIR other soldiers of ours at a site
            RobotInfo[] rs = Mem.robots;
            int n = 0;
            for (int k = rs.length; --k >= 0; ) {
                RobotInfo q = rs[k];
                if (q.type == UnitType.SOLDIER && q.team == G.me && q.location.distanceSquaredTo(c) <= 8 && ++n > Plan.SRP_PAIR) return;
            }
        }
        srpBestScore = score;
        srpBest = c;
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

    /** lc25el: no paid marking. The centre is painted first and marked (free: it claims the site for every unit of ours that
     *  sees it, and tells ring repair and passing soldiers what the 25 tiles are for), then the walk round it paints the
     *  rest; 200 chips finish it. A pattern of ours that disagrees with this one and is further along has the right of
     *  way */
    static void buildSrp(MapLocation c) throws GameActionException {
        int x = c.x, y = c.y;
        long bit = 1L << x;
        if ((Mem.bbC[y] & bit) != 0 && G.rc.canSenseLocation(c)) { Jobs.set(Plan.EXPLORE, null, "srp active"); return; }
        if ((G.round + G.id) % 4 == 0) {
            for (int s = Mem.nRuin; --s >= 0; ) {
                int d = G.cheb(Mem.ruin[s], c);
                if (d <= 2 || (d <= 4 && srpZone(s))) { skipSrp(c, 400); Jobs.set(Plan.EXPLORE, null, "srp overlaps a ruin"); return; }
            }
        }
        Pat.look(x, y, Pat.SRP, Pat.FULL);
        if (Pat.en != 0) { skipSrp(c, 100); Jobs.set(Plan.EXPLORE, null, "srp has enemy paint"); return; }
        if (Pat.unk != 0 && Pat.win(Mem.bbWall, x - 2, y) != 0) { skipSrp(c, 400); Jobs.set(Plan.EXPLORE, null, "srp blocked"); return; }
        int left = Integer.bitCount(Pat.wrong);
        if (Pat.held(x, y, Pat.SRP) != 0 || (Pat.unk == 0 && Pat.clash(x, y, 25 - left))) {
            skipSrp(c, Plan.SRP_SKIP);
            if ((Mem.bbK[y] & bit) != 0 && G.rc.canRemoveMark(c)) { G.rc.removeMark(c); unmark(x, y); }
            Jobs.set(Plan.EXPLORE, null, "srp clashes with a pattern");
            return;
        }
        // The centres that could disagree with this one lie up to 4 away, and only from the centre itself are they all in
        // sight. lc25em repainted tiles of finished patterns it had not seen: 7.8 patterns a big-map game were broken by
        // the builder of another one next to it, some pairs took turns for 100 rounds and neither ever paid
        if (srpX != x || srpY != y) { srpX = x; srpY = y; srpSeen = false; }
        if (G.here.equals(c) || (G.here.distanceSquaredTo(c) <= 2 && G.rc.canSenseRobotAtLocation(c))) srpSeen = true;
        int held = srpSeen ? 0 : Pat.wrong & (Pat.win(Mem.bbS, x - 2, y) | Pat.win(Mem.bbP, x - 2, y));
        if (held != 0) {
            Pat.wrong &= ~held;
            if (G.rc.isActionReady() && G.rc.getPaint() >= 5) paintNear(c, 0, 0);
            Nav.goTo(c);
            if (G.rc.isActionReady() && G.rc.getPaint() >= 5) paintNear(c, 0, 0);
            Pat.wrong |= held;
            mark(c);
            noteLeft(c, 999);
            G.why("srp", c, "look first, " + Integer.bitCount(Pat.wrong) + " left");
            return;
        }
        if (Pat.wrong != 0) {
            boolean mine = (Mem.bbK[y] & bit) != 0;
            if ((Pat.wrong & 4096) != 0 && G.rc.isActionReady() && G.rc.getPaint() >= 5) {   // the centre first
                if (G.here.distanceSquaredTo(c) > 9) Nav.goTo(c);
                put(x, y, 4096);
            }
            paintRound(c, !mine);
            mark(c);
            left = Integer.bitCount(Pat.wrong);
            noteLeft(c, Pat.unk == 0 ? left : 999);
            G.why("srp", c, "paint " + left + " left");
            if (left > 0 || Pat.unk != 0) return;
        }
        if (Pat.unk != 0 || G.here.distanceSquaredTo(c) > ((Mem.bbK[y] & bit) != 0 ? 8 : 2)) Nav.goTo(c);
        mark(c);
        if (G.rc.canCompleteResourcePattern(c)) {
            G.rc.completeResourcePattern(c);
            Mem.bbC[y] |= bit;
            Jobs.set(Plan.EXPLORE, null, "srp done " + x + "," + y);
            return;
        }
        G.why("srp", c, G.rc.getMoney() < 200 ? "wait chips" : "not accepted, unseen " + Integer.bitCount(Pat.unk) + " d2 " + G.here.distanceSquaredTo(c));
        if (G.rc.getMoney() < 200) Jobs.progress();
    }

    static int srpX = -1, srpY = -1;   // the pattern of my job, and whether I have stood on its centre
    static boolean srpSeen;

    /** our mark on the centre of a pattern begun, once it has our secondary paint and I am within r2 2 */
    static void mark(MapLocation c) throws GameActionException {
        long bit = 1L << c.x;
        if ((Mem.bbK[c.y] & bit) != 0 || (Mem.bbS[c.y] & bit) == 0 || G.here.distanceSquaredTo(c) > 2 || !G.rc.canMark(c)) return;
        G.rc.mark(c, true);
        Mem.tile[c.y * G.W + c.x] |= 8;
        Mem.bbK[c.y] |= bit;
    }

    static void unmark(int x, int y) {
        Mem.tile[y * G.W + x] &= ~8;
        Mem.bbK[y] &= ~(1L << x);
        Mem.bbC[y] &= ~(1L << x);
    }
}
