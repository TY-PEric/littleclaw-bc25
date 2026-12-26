package lc25;

import battlecode.common.*;

/** Soldiers: build towers on free ruins, build resource patterns (SRP), paint territory, hit enemy towers
 *  with a friend (attack then step out), refill at towers. One task at a time, kept until done or stuck. */
public class Soldier {
    static final int EXPLORE = 0, REFILL = 1, TOWER = 2, SRP = 3, ATTACK = 4;
    static final String[] NAMES = {"explore", "refill", "tower", "srp", "attack"};
    static int task = EXPLORE;
    static MapLocation tl;
    static int since, lastProgress;
    static MapLocation resume;
    static int resumeTask;

    // SRP sites we gave up on or finished: center index -> round until we skip it
    static int[] srpSkip;

    static void turn() throws GameActionException {
        Unit.start("SOL");
        if (srpSkip == null) srpSkip = new int[G.W * G.H / 16 + 64];
        decide();
        G.prof();
        act();
        G.prof();
        Comms.unitSend();
    }

    static void setTask(int t, MapLocation l, String why) {
        if (t != task || l == null || tl == null || !l.equals(tl)) {
            task = t;
            tl = l;
            since = G.round;
            lastProgress = G.round;
        }
        G.why(NAMES[t], l, why);
    }

    static void decide() throws GameActionException {
        int paint = G.rc.getPaint();
        int r = G.round;
        if (task != REFILL && paint < 40) {
            MapLocation t = Mem.allyTowerFor(60);
            if (t != null) {
                if (task == TOWER || task == SRP) { resume = tl; resumeTask = task; }
                setTask(REFILL, t, "paint " + paint);
                return;
            }
        }
        switch (task) {
            case REFILL: {
                if (paint >= 150) {
                    if (resume != null) { setTask(resumeTask, resume, "back after refill"); resume = null; }
                    else setTask(EXPLORE, null, "refilled");
                } else {
                    MapLocation t = Mem.allyTowerFor(30);
                    if (t == null) setTask(EXPLORE, null, "no tower with paint");
                    else if (!t.equals(tl)) setTask(REFILL, t, "other tower");
                }
                break;
            }
            case TOWER: {
                int s = Mem.slotAt(tl);
                if (s < 0 || Mem.owner[s] != 0) { setTask(EXPLORE, null, "ruin taken"); break; }
                if (r - since > 150 || r - lastProgress > 40) {
                    Mem.blockedUntil[s] = r + 120;
                    setTask(EXPLORE, null, "tower stuck");
                }
                break;
            }
            case SRP: {
                if (r - since > 90 || r - lastProgress > 30) {
                    skipSrp(tl, 150);
                    setTask(EXPLORE, null, "srp stuck");
                }
                break;
            }
            case ATTACK: {
                int s = Mem.slotAt(tl);
                if (s < 0 || Mem.owner[s] != 2) { setTask(EXPLORE, null, "enemy tower gone"); break; }
                if (G.rc.getHealth() < 80) { setTask(EXPLORE, null, "low hp"); break; }
                break;
            }
            default:
                break;
        }
        if (task != EXPLORE) return;
        RobotInfo et = Mem.nearestEnemyTower;
        if (et != null && G.rc.getHealth() >= 150 && paint >= 60 && Mem.typeCode(et.type) != 2
                && Unit.alliesNear(et.location, 25) >= 1) {
            setTask(ATTACK, et.location, "enemy tower, friend near");
            return;
        }
        MapLocation fr = Mem.nearestFreeRuin;
        if (fr != null && G.rc.getNumberTowers() < 25 && Unit.soldiersNear(fr, 8) < 2) {
            setTask(TOWER, fr, "free ruin");
            return;
        }
        if (r > 30 && r != G.spawnRound && G.rc.getMoney() >= 250 && paint >= 100 && (r + G.id) % 3 == 0) {
            MapLocation c = srpSite();
            if (c != null) { setTask(SRP, c, "srp site"); return; }
        }
        G.why("explore", Nav.exploreT, "nothing better");
    }

    static void act() throws GameActionException {
        switch (task) {
            case REFILL:
                if (!Unit.refill(tl)) setTask(EXPLORE, null, "tower gone");
                paintAny();
                break;
            case TOWER: buildTower(); break;
            case SRP: buildSrp(); break;
            case ATTACK: attackTower(); break;
            default: explore(); break;
        }
    }

    // ---------------- patterns ----------------
    static MapLocation pNext;
    static boolean pNextSec;
    static int pMarked, pMismatch, pEnemy, pUnknown;

    /** look at the 5x5 around c: count our marks, tiles whose paint differs from the mark, enemy paint */
    static void patternState(MapLocation c, boolean tower) {
        pNext = null;
        pMarked = pMismatch = pEnemy = pUnknown = 0;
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
            int i = pNext.y * G.W + pNext.x;
            Mem.tile[i] = (Mem.tile[i] & ~7) | (pNextSec ? Mem.ALLY_S : Mem.ALLY_P);
            lastProgress = G.round;
            return true;
        }
        return false;
    }

    static UnitType chooseTowerType() {
        int n = G.rc.getNumberTowers();
        int money = Mem.countTowers(1, 1), paintT = Mem.countTowers(1, 0);
        if (Mem.nEnemyUnits >= 3 && n >= 6) return UnitType.LEVEL_ONE_DEFENSE_TOWER;
        if (n < 4) return UnitType.LEVEL_ONE_MONEY_TOWER;
        return paintT < 2 * money ? UnitType.LEVEL_ONE_PAINT_TOWER : UnitType.LEVEL_ONE_MONEY_TOWER;
    }

    static final UnitType[] TOWER_TYPES = {UnitType.LEVEL_ONE_PAINT_TOWER, UnitType.LEVEL_ONE_MONEY_TOWER, UnitType.LEVEL_ONE_DEFENSE_TOWER};

    static void buildTower() throws GameActionException {
        MapLocation ru = tl;
        patternState(ru, true);
        if (pMarked == 0) {
            if (G.here.distanceSquaredTo(ru) > 2) Nav.goTo(ru);
            UnitType tt = chooseTowerType();
            if (G.rc.canMarkTowerPattern(tt, ru)) {
                G.rc.markTowerPattern(tt, ru);
                lastProgress = G.round;
                G.why("tower", ru, "marked " + G.tname(tt) + Mem.typeCode(tt));
            } else G.why("tower", ru, "going to mark");
            paintAny();
            return;
        }
        if (pMismatch > 0) {
            paintNext();
            G.why("tower", ru, "paint " + pMismatch + " left" + (pEnemy > 0 ? ", enemy " + pEnemy : ""));
            return;
        }
        if (pEnemy > 0) {
            if (G.round - lastProgress > 8) {
                int s = Mem.slotAt(ru);
                if (s >= 0) Mem.blockedUntil[s] = G.round + 60;
                setTask(EXPLORE, null, "ruin blocked by enemy paint");
                return;
            }
            G.why("tower", ru, "enemy paint " + pEnemy + " blocks");
            if (G.here.distanceSquaredTo(ru) > 8) Nav.goTo(ru);
            paintAny();
            return;
        }
        if (G.here.distanceSquaredTo(ru) > 2) Nav.goTo(ru);
        for (UnitType tt : TOWER_TYPES) {
            if (G.rc.canCompleteTowerPattern(tt, ru)) {
                G.rc.completeTowerPattern(tt, ru);
                int s = Mem.slotAt(ru);
                if (s >= 0) Mem.setRuin(s, 1, Mem.typeCode(tt), 500, G.round + 1);
                setTask(EXPLORE, null, "built " + G.tname(tt) + Mem.typeCode(tt));
                return;
            }
        }
        if (G.rc.getMoney() < 1000) { lastProgress = G.round; G.why("tower", ru, "wait chips " + G.rc.getMoney()); }
        else G.why("tower", ru, "pattern not accepted");
        paintAny();
    }

    // ---------------- SRP ----------------
    static int srpKey(MapLocation c) {
        return (c.y / 4) * ((G.W + 3) / 4) + (c.x / 4);
    }

    static void skipSrp(MapLocation c, int rounds) {
        if (c == null) return;
        int k = srpKey(c);
        if (k >= 0 && k < srpSkip.length) srpSkip[k] = G.round + rounds;
    }

    /** a resource-pattern center on the 4-grid (x%4==2, y%4==2) near me that is all paintable, has no enemy paint,
     *  is not next to a ruin, and still has tiles to paint */
    static MapLocation[] nearRuins = new MapLocation[16];
    static int nNearRuins;

    static MapLocation srpSite() throws GameActionException {
        MapLocation h = G.here;
        MapLocation best = null;
        nNearRuins = 0;
        for (int s = Mem.nRuin; --s >= 0 && nNearRuins < 16; ) if (G.cheb(Mem.ruin[s], h) <= 10) nearRuins[nNearRuins++] = Mem.ruin[s];
        int bd = 1 << 30;
        int x0 = h.x - 6, x1 = h.x + 6, y0 = h.y - 6, y1 = h.y + 6;
        for (int cx = x0 + ((2 - x0) % 4 + 4) % 4; cx <= x1; cx += 4) {
            if (cx < 2 || cx > G.W - 3) continue;
            for (int cy = y0 + ((2 - y0) % 4 + 4) % 4; cy <= y1; cy += 4) {
                if (cy < 2 || cy > G.H - 3) continue;
                MapLocation c = new MapLocation(cx, cy);
                int d = h.distanceSquaredTo(c);
                if (d >= bd) continue;
                int k = srpKey(c);
                if (k < srpSkip.length && srpSkip[k] > G.round) continue;
                if (!srpOk(c)) continue;
                bd = d;
                best = c;
            }
        }
        return best;
    }

    static boolean srpOk(MapLocation c) throws GameActionException {
        // no ruin whose 5x5 overlaps
        for (int s = nNearRuins; --s >= 0; ) if (G.cheb(nearRuins[s], c) <= 4) return false;
        int w = G.W;
        int[] t = Mem.tile;
        int todo = 0;
        for (int dx = -2; dx <= 2; dx++) {
            for (int dy = -2; dy <= 2; dy++) {
                int v = t[(c.y + dy) * w + (c.x + dx)];
                int code = v & 7;
                if (code == Mem.UNK || code == Mem.WALL || code == Mem.RUIN || code == Mem.ENEMY) return false;
                boolean sec = ((Mem.PAT_SRP >> ((dx + 2) * 5 + (dy + 2))) & 1) != 0;
                if (code != (sec ? Mem.ALLY_S : Mem.ALLY_P)) todo++;
            }
        }
        if (todo == 0) {
            // fully painted: done already, or just needs completing
            if (G.rc.canSenseLocation(c) && G.rc.senseMapInfo(c).isResourcePatternCenter()) { skipSrp(c, 400); return false; }
        }
        return true;
    }

    static void buildSrp() throws GameActionException {
        MapLocation c = tl;
        if (G.rc.canSenseLocation(c) && G.rc.senseMapInfo(c).isResourcePatternCenter()) {
            skipSrp(c, 400);
            setTask(EXPLORE, null, "srp active");
            return;
        }
        patternState(c, false);
        if (pEnemy > 0) { skipSrp(c, 100); setTask(EXPLORE, null, "srp has enemy paint"); return; }
        if (pMarked < 25) {
            if (G.here.distanceSquaredTo(c) > 8) Nav.goTo(c);
            if (G.rc.canMarkResourcePattern(c)) {
                G.rc.markResourcePattern(c);
                lastProgress = G.round;
                G.why("srp", c, "marked");
            } else G.why("srp", c, "going to mark");
            paintAny();
            return;
        }
        if (pMismatch > 0) {
            paintNext();
            G.why("srp", c, "paint " + pMismatch + " left");
            return;
        }
        if (G.here.distanceSquaredTo(c) > 8) Nav.goTo(c);
        if (G.rc.canCompleteResourcePattern(c)) {
            G.rc.completeResourcePattern(c);
            skipSrp(c, 400);
            setTask(EXPLORE, null, "srp done");
            return;
        }
        G.why("srp", c, G.rc.getMoney() < 200 ? "wait chips" : "not accepted");
        if (G.rc.getMoney() < 200) lastProgress = G.round;
    }

    // ---------------- fighting a tower ----------------
    static void attackTower() throws GameActionException {
        MapLocation t = tl;
        int d = G.here.distanceSquaredTo(t);
        if (G.rc.isActionReady() && G.rc.getPaint() >= 5) {
            if (d > 9 && G.rc.isMovementReady()) {
                Direction best = null;
                int bd = d;
                for (Direction c : G.DIRS) {
                    if (!G.rc.canMove(c)) continue;
                    int nd = G.here.add(c).distanceSquaredTo(t);
                    if (nd < bd) { bd = nd; best = c; }
                }
                if (best != null && (bd <= 9 || d > 25)) Nav.move(best);
            }
            if (G.rc.canAttack(t)) {
                G.rc.attack(t);
                G.why("attack", t, "hit");
            } else G.why("attack", t, "approach");
            if (G.here.distanceSquaredTo(t) <= 9 && G.rc.isMovementReady()) Nav.away(t);
        } else {
            if (d <= 9) Nav.away(t);
            G.why("attack", t, "cooldown, out of range");
        }
    }

    // ---------------- painting while walking ----------------
    static void explore() throws GameActionException {
        paintAny();
        MapLocation e = Mem.nearestEmpty;
        MapLocation t = (e != null && G.here.distanceSquaredTo(e) > 2) ? e : Nav.explore();
        Nav.goTo(t);
        paintAny();
        if (task == EXPLORE) G.why("explore", t, e != null ? "empty tile" : "explore target");
    }

    /** paint one tile: a marked tile with the wrong color, else the tile under me, else the nearest empty unmarked tile */
    static void paintAny() throws GameActionException {
        if (!G.rc.isActionReady() || G.rc.getPaint() < 25) return;
        MapLocation h = G.here;
        int w = G.W;
        int[] t = Mem.tile;
        MapLocation best = null;
        boolean bestSec = false;
        int bs = 1 << 30;
        for (int dx = -3; dx <= 3; dx++) {
            int x = h.x + dx;
            if (x < 0 || x >= w) continue;
            for (int dy = -3; dy <= 3; dy++) {
                int d = dx * dx + dy * dy;
                if (d > 9) continue;
                int y = h.y + dy;
                if (y < 0 || y >= G.H) continue;
                int v = t[y * w + x];
                int code = v & 7, mk = (v >> 3) & 3;
                int s;
                boolean sec = false;
                if (mk != 0) {
                    int want = mk == 2 ? Mem.ALLY_S : Mem.ALLY_P;
                    if (code == want || code == Mem.ENEMY || code == Mem.UNK) continue;
                    s = d;
                    sec = mk == 2;
                } else if (code == Mem.EMPTY) {
                    s = 100 + d;
                } else continue;
                if (s < bs) { bs = s; best = new MapLocation(x, y); bestSec = sec; }
            }
        }
        if (best != null && G.rc.canAttack(best)) {
            G.rc.attack(best, bestSec);
            int i = best.y * w + best.x;
            t[i] = (t[i] & ~7) | (bestSec ? Mem.ALLY_S : Mem.ALLY_P);
        }
    }
}
