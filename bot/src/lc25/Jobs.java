package lc25;

import battlecode.common.*;

/** The one dispatcher for soldiers, splashers and moppers. Each turn: refill if low, drop the current job if it
 *  ended, list this unit's candidate jobs, score each as Plan.value - distance - crowding, and switch only if the
 *  best beats the current job by Plan.SWITCH (TOWER, SRP, ATTACK, CLEAN are locked this way; tile jobs are
 *  re-picked freely because the nearest tile changes as the unit moves). Nothing else may pick a job. */
public class Jobs {
    static int job = Plan.EXPLORE;
    static MapLocation tgt;
    static int since, lastProgress;
    static int resumeJob = -1;
    static int rbWait;   // v1.9 supply: turns spent next to a dry target tower waiting for it to rebuild
    static MapLocation resumeT;
    static int[] skipClean = new int[Mem.MAXR];

    // best candidate this turn
    static int bJob, bScore;
    static MapLocation bT;
    static String bWhy;

    /** lc25el claims: the free ruin this soldier is committed to (a refill trip in between keeps it), or -1 */
    static int claimSlot() {
        MapLocation t = job == Plan.TOWER ? tgt : (job == Plan.REFILL && resumeJob == Plan.TOWER ? resumeT : null);
        if (t == null) return -1;
        int s = Mem.slotAt(t);
        return s >= 0 && Mem.owner[s] == 0 ? s : -1;
    }

    static void progress() {
        lastProgress = G.round;
    }

    static void set(int j, MapLocation t, String why) {
        if (j != job || t == null || tgt == null || !t.equals(tgt)) {
            job = j;
            tgt = t;
            rbWait = 0;
            since = G.round;
            lastProgress = G.round;
        }
        G.why(Plan.NAMES[j], t, why);
    }

    static boolean locked(int j) {
        return j == Plan.TOWER || j == Plan.SRP || j == Plan.ATTACK || j == Plan.CLEAN || j == Plan.RING;
    }

    // lc25cc: targets the pathing went round with both hands without reaching (Nav.unreachable): the job ends and they
    // are skipped until memory learns a new wall or a tower changes hands (an event, not a timer). lc25cb kept such
    // jobs: explore, refill and clean targets behind walls and tower ranges parked units for 50-200 turns.
    static MapLocation[] noWay = new MapLocation[4];
    static int nNoWay, noWayVer = -1, noWayNext;

    static boolean isNoWay(MapLocation t) {
        if (nNoWay == 0 || t == null) return false;
        if (noWayVer != Mem.wallVer + Mem.towerVer) { nNoWay = 0; return false; }
        for (int k = nNoWay; --k >= 0; ) if (G.cheb(noWay[k], t) <= 2) return true;
        return false;
    }

    static final int[] farUntil = new int[Mem.MAXR];   // by ruin: left alone until this round (came no nearer, or nothing to do there), whatever walls are learned meanwhile

    static void giveUp(MapLocation t) {
        int s = Mem.slotAt(t);
        if (s >= 0) farUntil[s] = G.round + Plan.FAR_SKIP;
        else addNoWay(t);
    }

    static void addNoWay(MapLocation t) {
        int v = Mem.wallVer + Mem.towerVer;
        if (noWayVer != v) { nNoWay = 0; noWayVer = v; }
        if (nNoWay < 4) noWay[nNoWay++] = t;
        else { noWay[noWayNext] = t; noWayNext = (noWayNext + 1) & 3; }
    }

    static void pick() throws GameActionException {
        UnitType ty = G.type;
        int paint = G.rc.getPaint();
        if (tgt != null && Nav.unreachable && Nav.dest != null && G.cheb(Nav.dest, tgt) <= 2) {
            addNoWay(tgt);
            if (resumeJob >= 0 && resumeT != null && G.cheb(resumeT, tgt) <= 2) resumeJob = -1;
            set(Plan.EXPLORE, null, "no way");
            tgt = null;
        }
        if (tgt != null && (job == Plan.CLEAN || job == Plan.REPAINT || job == Plan.MOP || job == Plan.ATTACK && ty == UnitType.SPLASHER)) {
            int d = G.cheb(G.here, tgt);
            if (!tgt.equals(rgT)) { rgT = tgt; rgBest = d; rgR = G.round; }
            else if (d < rgBest) { rgBest = d; rgR = G.round; }
            else if (d > 4 && G.round - rgR > Plan.REACH_STALL + d / 2) {
                giveUp(tgt);
                G.trig[8]++;
                set(Plan.EXPLORE, null, "no step nearer");
                tgt = null;
                rgT = null;
            }
        } else rgT = null;   // a refill trip or another job in between starts the count again
        int lo = Plan.refillLo(ty);
        // lc25eh health: a mopper loses 2 paint a turn off our paint (4 on the enemy's): 2 a step to the nearest paint
        // tower more to spare
        // lc25eo: 3 a step to the tower the trip goes to, 10 more on enemy paint: rounds 200-350 10 moppers a game starved, 300 chips
        // each, 15 turns after falling under 40 paint, half of them with the nearest tower that had any 9 steps away or more
        if (ty == UnitType.MOPPER && job != Plan.REFILL && paint < 80) {
            MapLocation pt = Mem.towerFor(Plan.towerMinPaint(ty), ty.paintCapacity - paint);
            if (pt == null) pt = Mem.nearestPaintTower();
            if (pt != null) lo = Math.min(80, lo + 3 * G.cheb(G.here, pt) + (Mem.code(G.here.x, G.here.y) == Mem.ENEMY ? 10 : 0));
        }
        // lc25eo: the farther the tower, the earlier. A soldier left with 31 paint on average whatever the way; under half
        // its paint a step takes up to 1.9 turns and it loses 1.5-2 a turn (enemy moppers): of the trips of 9-12 steps 37%
        // (rounds 60-200) and 53% (200-350) ended with a dead soldier, of those of 0-4 steps 4% and 14%
        else if (job != Plan.REFILL && paint >= lo && paint < 100 && ty != UnitType.MOPPER && G.round > 30 && Clock.getBytecodesLeft() > 5000) {
            MapLocation pt = Mem.towerFor(Plan.towerMinPaint(ty), ty.paintCapacity - paint);
            if (pt != null) {
                int d = G.cheb(G.here, pt);
                if (ty == UnitType.SPLASHER) { if (d > 8) lo = 100; }
                else if (d > 4) lo = Math.min(100, lo + 3 * (d - 4));
            }   // ne01
        }
        if (job != Plan.REFILL && job != Plan.ATTACK && job != Plan.KEEP && Mem.richTower != null) {
            if (ty == UnitType.SOLDIER) {
                boolean busyBuild = (job == Plan.TOWER || job == Plan.SRP || job == Plan.RING);
                int closeThr = 110;   // ne05
                if (Mem.richTowerD <= 4 && paint < closeThr) lo = Math.max(lo, closeThr);
                else if (!busyBuild && Mem.richTowerD <= 7 && paint < 90) lo = Math.max(lo, 90);
            } else if (ty == UnitType.SPLASHER) {
                if (Mem.richTowerD <= 5 && paint < 150) lo = Math.max(lo, 150);
                else if (Mem.richTowerD <= 9 && paint < 110) lo = Math.max(lo, 110);
            }
        }
        // lc25eo: at the enemy tower a soldier stays while it can hit (5 paint each): most of those far from home die on the way back
        if (job == Plan.ATTACK && ty == UnitType.SOLDIER && G.round >= Plan.PUSH_FROM && tgt != null && G.cheb(G.here, tgt) <= 6) lo = Plan.PUSH_STAY;
        if (job == Plan.KEEP) lo = Math.min(lo, 20);   // lc25eo: it stands on our paint and loses none
        if (job != Plan.REFILL && paint < lo && !(ty == UnitType.SOLDIER && (job == Plan.TOWER || job == Plan.SRP)
                && paint > 0 && Soldier.canFinish(job, tgt, paint))) {
            MapLocation t = Mem.towerFor(Plan.towerMinPaint(ty), ty.paintCapacity - paint);
            String why = "paint " + paint;
            // lc25dq: too little paint to work and no tower known to hold any: wait at the nearest paint tower
            // lc25eh health: a mopper too (it works at 0 paint until it starves)
            if (t == null && (paint < Plan.actMin(ty) || ty == UnitType.MOPPER)) { t = Mem.nearestPaintTower(); why = "wait for paint " + paint; }
            if (t != null) {
                if (locked(job) && job != Plan.ATTACK) { resumeJob = job; resumeT = tgt; }
                set(Plan.REFILL, t, why);
                return;
            }
        }
        if (job == Plan.REFILL) {
            // lc25eo: a splasher that got two splashes' worth on the way goes back to work when the rest of the way is long for what it brings
            if (paint >= Plan.refillHi(ty) || ty == UnitType.SPLASHER && paint >= 110 && tgt != null && 13 * (G.cheb(G.here, tgt) - 1) > ty.paintCapacity - paint) {
                if (resumeJob >= 0) {
                    int j = resumeJob;
                    resumeJob = -1;
                    set(j, resumeT, "back after refill");
                } else set(Plan.EXPLORE, null, "refilled");
            } else {
                int s = tgt == null ? -1 : Mem.slotAt(tgt);
                if (s >= 0 && Mem.owner[s] == 1 && Mem.tpaint[s] >= 30) return;   // keep going to the same tower
                // v1.9 supply: a dry tower that can blow itself up and rebuild gives 500 once someone stands next to it,
                // so walk there and wait beside it a few turns; if it does not rebuild (pattern broken, enemies), skip it
                if (s >= 0 && G.rc.getMoney() >= Plan.REBUILD_CHIPS && Mem.rebuildable(s)) {
                    if (G.here.distanceSquaredTo(tgt) > 2) return;
                    if (++rbWait <= 3) {
                        G.trig[5]++;
                        G.why(Plan.NAMES[job], tgt, "wait rebuild");
                        return;
                    }
                    Mem.noRb[s] = G.round + 100;
                    G.trig[4]++;
                }
                // the tower ran dry: with a fair load go back to work instead of walking to the next tower
                if (paint >= Plan.refillLo(ty) + 40) {
                    G.trig[3]++;
                    if (resumeJob >= 0) {
                        int j = resumeJob;
                        resumeJob = -1;
                        set(j, resumeT, "back, tower dry");
                        return;
                    }
                    // v1.9 fix: no return here, the job choice below gives EXPLORE a target (lc25m returned with a
                    // null target and the unit threw on it, one lost turn each time)
                    set(Plan.EXPLORE, null, "tower dry");
                } else {
                    MapLocation t = Mem.towerFor(30, ty.paintCapacity - paint);
                    // lc25dq: with too little paint to work, going back to work only stands at a job it cannot do:
                    // wait (off the tower, Unit.refill) at the nearest paint tower, which fills by itself
                    if (t == null && (paint < Plan.actMin(ty) || ty == UnitType.MOPPER)) {
                        MapLocation pt = Mem.nearestPaintTower();
                        if (pt != null) {
                            if (s >= 0 && Mem.ttype[s] == 0 && Mem.owner[s] == 1) pt = tgt;
                            set(Plan.REFILL, pt, "wait for paint " + paint);
                            return;
                        }
                    }
                    if (t == null) set(Plan.EXPLORE, null, "no tower with paint");
                    else {
                        set(Plan.REFILL, t, "other tower");
                        return;
                    }
                }
            }
        }
        String end = ended();
        if (end != null) set(Plan.EXPLORE, null, end);

        bJob = -1;
        bScore = Integer.MIN_VALUE;
        bT = null;
        bWhy = null;
        if (ty == UnitType.SOLDIER) soldierJobs();
        else if (ty == UnitType.MOPPER) mopperJobs();
        else splasherJobs();

        if (bJob >= 0) {
            if (!locked(job) || tgt == null) { set(bJob, bT, bWhy); return; }
            int cur = Plan.value(job, ty) - Plan.distW(job) * G.cheb(G.here, tgt);
            if (bScore > cur + Plan.SWITCH) set(bJob, bT, bWhy + " beats " + Plan.NAMES[job]);
            return;
        }
        if (!locked(job) || tgt == null) {
            // lc25eo: the tower I keep: no search for anything else while it holds (a turn short of bytecodes sent him exploring and back: 60 stints of 3 turns a game)
            if (ty != UnitType.SOLDIER && G.round >= Plan.FRONT_FROM) {   // fm1: moppers too
                MapLocation f = Splasher.toFront();
                if (f != null) { set(Plan.EXPLORE, f, "to the front"); return; }
            }
            MapLocation ex = ty == UnitType.SOLDIER && Keep.s >= 0 && Keep.heldAt == G.round ? null : exploreTarget();
            // lc25eo: nothing to do and no place for a pattern: to the nearest enemy tower. At rounds 200-300 45% of our soldiers had no
            // job; a tower does not heal, and a soldier takes about 500 health off it before it has to leave
            if (ty == UnitType.SOLDIER && G.round >= Keep.ROUND && (Keep.s >= 0 && Keep.heldAt == G.round || (ex == null || ex != Site.t) && Clock.getBytecodesLeft() > 4000)) {
                MapLocation k = Keep.find();   // lc25eo: the forge first
                if (k != null) { set(Plan.KEEP, k, "nothing better"); return; }
            }
            idleN = G.round - idleAt <= 2 ? idleN + 1 : 0;   // so1: rule check-up
            idleAt = G.round;
            if (ty == UnitType.SOLDIER && G.round >= Plan.PUSH_FROM && paint >= Plan.PUSH_PAINT && G.rc.getHealth() >= Plan.PUSH_HP
                    && (ex == null || ex != Site.t) && (Site.stage == 0 && G.round < Site.next || idleN >= Plan.PUSH_IDLE)) {   // so1
                MapLocation e = pushTower();
                if (e != null) { set(Plan.ATTACK, e, "push"); return; }
            }
            set(Plan.EXPLORE, ex, ex != null && ex == Site.t ? "to a site" : "nothing better");
        }
    }

    static int idleAt = -9, idleN;   // so1: turns in a row with nothing to do

    static MapLocation pushTower() {
        MapLocation h = G.here, best = null;
        int bd = Plan.PUSH_FAR + 1;
        for (int s = Mem.nRuin; --s >= 0; ) {
            if (Mem.owner[s] != 2 || Mem.ttype[s] == 2) continue;
            int d = G.cheb(h, Mem.ruin[s]);
            if (d < bd && !isNoWay(Mem.ruin[s])) { bd = d; best = Mem.ruin[s]; }
        }
        return best;
    }

    /** null while the current job can go on, else why it ended (and what we learned) */
    static String ended() {
        int r = G.round;
        if (danger(job, tgt)) return "in tower range";
        if (job == Plan.EXPLORE) return null;   // ne01
        if (tgt == null) return "no target";
        switch (job) {
            case Plan.TOWER: {
                int s = Mem.slotAt(tgt);
                if (s < 0 || Mem.owner[s] != 0) return "ruin taken";
                if (Comms.lost == s) { Comms.lost = -1; return "another soldier has it"; }   // lc25el claims
                // lc25dk (from lc25de): at 25 towers no pattern is accepted; the job comes back by itself once one of ours
                // falls
                if (G.rc.getNumberTowers() >= GameConstants.MAX_NUMBER_OF_TOWERS) return "tower cap";
                if (r - since > Plan.TOWER_MAX || r - lastProgress > Plan.TOWER_STALL) {
                    Mem.blockedUntil[s] = r + Plan.TOWER_BLOCK;
                    Mem.blockDirty[s] = false;
                    return "tower stuck";
                }
                return null;
            }
            case Plan.SRP:
                if (r - since > Plan.SRP_MAX || r - lastProgress > Plan.SRP_STALL) {
                    Soldier.skipSrp(tgt, Plan.SRP_SKIP);
                    return "srp stuck";
                }
                return null;
            case Plan.ATTACK: {
                int s = Mem.slotAt(tgt);
                if (s < 0 || Mem.owner[s] != 2) return "enemy tower gone";
                if (Mem.ttype[s] == 2 && G.type == UnitType.SOLDIER && !Plan.rushNow()) return "a defense tower";   // fm1
                if (G.rc.getHealth() < Plan.retreatHp(G.type)) return "low hp";
                return null;
            }
            case Plan.CLEAN: {
                int s = Mem.slotAt(tgt);
                if (s < 0 || Mem.owner[s] != 0 || Mem.dirty[s] == 0) return "ruin clean";
                if (Unit.enough(tgt)) { skipClean[s] = r + 30; return "enough of us there"; }
                if (r - since > Plan.CLEAN_MAX) {
                    skipClean[s] = r + Plan.CLEAN_SKIP;
                    return "clean timeout";
                }
                return null;
            }
            case Plan.MOP: case Plan.REPAINT:
                return Mem.code(tgt.x, tgt.y) == Mem.ENEMY ? null : "paint gone";
            case Plan.PAINT:
                return Mem.code(tgt.x, tgt.y) == Mem.EMPTY ? null : "painted";
            case Plan.RING:
                if (Mem.ringSite == null) return "ring done";
                return r - since > Plan.RING_MAX ? "ring timeout" : null;
            default:
                return null;
        }
    }

    /** lc25ca: the target is in a known enemy tower's range, and the job is not one that goes there anyway (attack,
     *  refill). The pathing keeps out of tower ranges and stops at the edge, so such a job never gets done: an event,
     *  not a timer; it comes back once the tower is gone. */
    static boolean danger(int j, MapLocation t) {
        return t != null && Mem.net > 0 && j != Plan.ATTACK && j != Plan.REFILL && Nav.inTowerRange(t);
    }

    static void consider(int j, MapLocation t, int crowd, String why) {
        if (t == null || danger(j, t) || isNoWay(t)) return;
        if (Plan.TURTLE && G.home != null && G.cheb(G.home, t) > Plan.TURTLE_R) return;
        int v = Plan.value(j, G.type);
        if (v <= 0) return;
        int s = v - Plan.distW(j) * G.cheb(G.here, t) - Plan.CROWD * crowd;
        if (s > bScore) { bScore = s; bJob = j; bT = t; bWhy = why; }
    }

    static void soldierJobs() throws GameActionException {
        int r = G.round, paint = G.rc.getPaint();
        if (G.rc.getNumberTowers() < 25) {
            // v1.10 opening module: the nearest free ruin no closer soldier of ours can see; else join one as before
            MapLocation fr = (job != Plan.TOWER || ((r + G.id) % 3) == 0) ? freeRuinFor() : null;
            if (fr != null) {
                int fs = Mem.slotAt(fr);
                consider(Plan.TOWER, fr, 0, fs >= 0 && Mem.dirty[fs] != 0 ? "contest ruin" : "free ruin, mine");   // lc25do
            }
            else {
                fr = Mem.nearestFreeRuin;
                if (fr == null) fr = Mem.knownFree;
                if (fr != null) {
                    int n = Unit.soldiersNear(fr, 8) - (G.here.distanceSquaredTo(fr) <= 8 ? 1 : 0);
                    int fs = Mem.slotAt(fr);   // lc25el: not one somebody is on his way to (joining the one at work there is fine)
                    if (n < 2 && (n > 0 || fs < 0 || Mem.clEnd[fs] <= r || !Mem.claimed(fs, fr, G.cheb(G.here, fr))))
                        consider(Plan.TOWER, fr, n, "free ruin");
                }
            }
        }
        boolean lean = Plan.lean();
        if (r >= 30 && (r + G.id) % 10 == 0 && r != G.spawnRound && Clock.getBytecodesLeft() > 9000) Keep.forges();   // lc25eo
        // lc25ek build economy: no search while a tower or pattern job is under way (it could not beat it anyway); off the
        // 4-grid too and SRP_REACH away once SRP_FREE_ROUND is past. lc25el: every turn (the scan costs half of what it
        // did), but not again near a place where nothing was found (Soldier.rest)
        boolean busy = tgt != null && (job == Plan.TOWER || job == Plan.SRP);
        if (r > (G.BIG ? 80 : 30) && !lean && !busy && r != G.spawnRound && paint >= Plan.SRP_MIN_PAINT
                && Plan.value(Plan.SRP, G.type) > 0 && Clock.getBytecodesLeft() > 8000) {   // ne05
            boolean free = bJob != Plan.TOWER && r > (G.BIG ? 80 : Plan.SRP_FREE_ROUND) && Plan.paintTowers() >= Plan.SRP_FREE_PAINT_TOWERS;
            MapLocation ss = Soldier.srpSite(free);
            if (ss == null && free) ss = Site.ready();   // lc25eo: the place I was walking to
            else Site.t = null;
            if (ss != null) consider(Plan.SRP, ss, 0, "srp site");
        }
        MapLocation et = Mem.nearestEnemyTower != null ? Mem.nearestEnemyTower.location : Mem.knownEnemy;
        if (et != null) {
            int s = Mem.slotAt(et);
            // lc25: a tower out of sight only once the search for a pattern place has come to nothing. Since the newborn hears where the towers stand, soldiers between two jobs left for one before
            // that search was through: rounds 200-249 a fifth less work on patterns
            if (s >= 0 && (job == Plan.ATTACK || Mem.nearestEnemyTower != null || Site.stage == 0 && G.round < Site.next || idleN >= Plan.PUSH_IDLE) && Plan.attackOk(G.type, Mem.ttype[s], et))
                consider(Plan.ATTACK, et, 0, "enemy tower");
        }
        boolean ground = Plan.groundOk(paint);   // lc25el
        if (!lean && ground) consider(Plan.PAINT, Mem.nearestEmpty, 0, "empty tile");   // v1.10 opening: explore for ruins instead
        if (G.BIG && !lean && !busy && (G.id % 3 == 0 || !ground)) consider(Plan.SCOUT, Scout.target(true), 0, "unseen cell");
        if (r >= Keep.ROUND && !lean && !locked(job)) {
            Keep.hold();
            MapLocation k = Keep.call();
            if (k != null) consider(Plan.KEEP, k, 0, "forge");
        }
        // v1.9 supply, step 3: chips piling up and the level-two money tower at home has no ring: paint it, so the tower
        // can blow itself up and come back with 500 paint whenever we have 2000 chips (it has no paint income)
        if (r > Plan.RING_ROUND && paint >= Plan.RING_PAINT && G.rc.getMoney() >= Plan.RING_CHIPS) {
            Soldier.ringCheck();
            if (Mem.ringSite != null) consider(Plan.RING, Mem.ringSite, Unit.soldiersNear(Mem.ringSite, 8)
                    - (G.here.distanceSquaredTo(Mem.ringSite) <= 8 ? 1 : 0), "home ring");
        }
    }

    /** v1.10 opening module: nearest known free ruin within Plan.SPREAD_R steps that no soldier of ours in sight is closer
     *  to (equal distance: the lower id has it) */
    static MapLocation freeRuinFor() {
        MapLocation h = G.here, best = null;
        RobotInfo[] rs = Mem.robots;
        int rnd = G.round, bd = Plan.SPREAD_R + 1;
        // lc25dd: after the opening window only a soldier at the ruin (within 2) has it. In rounds 61-150 a third of the
        // idle turns that had a free ruin in reach left it to a nearer teammate who was refilling, exploring, painting
        // empty tiles or on another tower (lc25dc against the champion, 146 of 451)
        boolean open = Plan.lean();
        for (int s = Mem.nRuin; --s >= 0; ) {
            if (Mem.owner[s] != 0 || Mem.info[s] == 0 || Mem.blockedUntil[s] > rnd) continue;
            MapLocation l = Mem.ruin[s];
            int d = G.cheb(h, l);
            if (d > Plan.SPREAD_R || (Mem.clEnd[s] > rnd && Mem.claimed(s, l, d))) continue;
            int e = d;
            // lc25do contest: a dirty ruin on our half or the middle with an empty tile I know of is still a tower job
            // (Plan.CONTEST_FARTHER): I paint the empty tiles, which locks the enemy out, then post it for a mopper
            if (Mem.dirty[s] != 0) {
                if (open || Plan.theirHalf(l) || Pat.empties(l) == 0) continue;
                e += Plan.CONTEST_FARTHER;
            }
            // lc25dd: a ruin already started counts as STARTED_NEARER steps nearer (lc25el: by our paint on it as last seen)
            if (Mem.stL[s] >= 2) e -= Plan.STARTED_NEARER;
            if (e >= bd || (Mem.net > 0 && Nav.inTowerRange(l))) continue;
            boolean taken = false;
            for (int k = rs.length; --k >= 0; ) {
                RobotInfo o = rs[k];
                if (o.team != G.me || o.type != UnitType.SOLDIER) continue;
                int oe = G.cheb(o.location, l);
                if (!open && oe > 2) continue;
                if (oe < d || (oe == d && o.ID < G.id)) { taken = true; break; }
            }
            if (!taken) { bd = e; best = l; }
        }
        return best;
    }

    static void mopperJobs() throws GameActionException {
        MapLocation dr = Mem.knownDirty;
        if (dr != null) consider(Plan.CLEAN, dr, Unit.typeNear(dr, 8, UnitType.MOPPER), "ruin has enemy paint");
        RobotInfo e = Mem.nearestEnemyUnit;
        if (e != null && !Nav.inTowerRange(e.location)) consider(Plan.HUNT, e.location, 0, "enemy " + G.tname(e.type));
        consider(Plan.MOP, Mem.nearestEnemyPaint, 0, "enemy paint");
    }

    static void splasherJobs() throws GameActionException {
        MapLocation et = Mem.nearestEnemyTower != null ? Mem.nearestEnemyTower.location : Mem.knownEnemy;
        if (et != null) {
            int s = Mem.slotAt(et);
            if (s >= 0 && farUntil[s] <= G.round && Plan.attackOk(G.type, Mem.ttype[s], et)) consider(Plan.ATTACK, et, 0, "enemy tower");
        }
        MapLocation dr = Mem.knownDirty;
        if (dr != null) consider(Plan.CLEAN, dr, Unit.typeNear(dr, 8, UnitType.SPLASHER), "ruin has enemy paint");
        // from round 100 only what pays: Aim has looked at all enemy paint in sight (a lone tile is for the moppers: one of ours stood by two of them for 60 turns), and empty ground worth a splash is
        // taken on the way whatever the job (Splasher.travel); going to the nearest empty tile went back and forth between a few leftovers
        if (G.round < Plan.FRONT_FROM || !Aim.bare()) consider(Plan.REPAINT, Mem.nearestEnemyPaint, 0, "enemy paint");
        if (G.round < Plan.FRONT_FROM) consider(Plan.PAINT, Mem.nearestEmpty, 0, "empty");
    }

    // ---------------- exploring: nearest unseen point of a 5-tile grid ----------------
    static MapLocation exT;
    static MapLocation rgT;   // lc25eh health: the target of the reach guard, the nearest we got (cheb) and when
    static int rgBest, rgR;
    static int exSince;

    static MapLocation exploreTarget() {
        MapLocation h = G.here;
        if (G.type == UnitType.SOLDIER && G.round > 40 && !Plan.lean() && (!G.BIG || G.id % 3 != 0) && Plan.paintTowers() >= Plan.SRP_FREE_PAINT_TOWERS && G.rc.getPaint() >= 70) {
            MapLocation st = Site.target();   // lc25eo: where another resource pattern may fit
            if (st != null) return st;
        }
        // lc25el: after the opening on big maps, by sector (Scout): my side first
        if (G.BIG && !Plan.rushNow() && !Plan.lean()) {
            MapLocation sc = Scout.target(true);
            if (sc == null) sc = Scout.target(false);
            if (sc != null) { exT = sc; exSince = G.round; return sc; }
        }
        if (exT != null && G.cheb(h, exT) > 2 && Mem.code(exT.x, exT.y) == Mem.UNK && G.round - exSince < Plan.EXPLORE_MAX
                && (Mem.net == 0 || !Nav.inTowerRange(exT)) && !isNoWay(exT)) return exT;
        if (exT != null && Clock.getBytecodesLeft() < 4000) return exT;
        exSince = G.round;
        if (Plan.rushNow() && G.home != null) {
            MapLocation m = Mem.mirror(G.home);
            if (Mem.code(m.x, m.y) == Mem.UNK && !isNoWay(m)) { exT = m; return exT; }
        }
        // nearest of 12 random unseen points on a 5-tile grid (cheap; a full sweep cost up to 4000 bytecodes)
        int bx = -1, by = -1, bd = 1 << 30;
        int hx = h.x, hy = h.y;
        int gw = (G.W + 2) / 5, gh = (G.H + 2) / 5;
        MapLocation home = G.home;
        if (!G.BIG) {
            for (int k = 12; --k >= 0; ) {
                int cx = 2 + 5 * G.rand(gw), cy = 2 + 5 * G.rand(gh);
                if (cx >= G.W || cy >= G.H || Mem.code(cx, cy) != Mem.UNK) continue;
                if (Plan.TURTLE && home != null && G.cheb(home, new MapLocation(cx, cy)) > Plan.TURTLE_R) continue;
                int ax = cx > hx ? cx - hx : hx - cx, ay = cy > hy ? cy - hy : hy - cy;
                int d = ax > ay ? ax : ay;
                if (d < bd && (Mem.net == 0 || !Nav.inTowerRange(new MapLocation(cx, cy)))
                        && (nNoWay == 0 || !isNoWay(new MapLocation(cx, cy)))) { bd = d; bx = cx; by = cy; }
            }
        } else {
            // nearest of 12 random unseen points on a 5-tile grid (cheap; a full sweep cost up to 4000 bytecodes).
            // v1.13 expansion: unseen by me and by the team as far as I know, ahead of my heading, on my side first
            int bpen = 0;
            MapLocation mh = home != null ? Mem.mirror(home) : null;
            for (int k = 12; --k >= 0; ) {
                int cx = 2 + 5 * G.rand(gw), cy = 2 + 5 * G.rand(gh);
                if (cx >= G.W || cy >= G.H || Mem.code(cx, cy) != Mem.UNK) continue;
                if (Mem.cellIsSeen((cy / 5) * Mem.CW + cx / 5)) continue;
                if (Plan.TURTLE && home != null && G.cheb(home, new MapLocation(cx, cy)) > Plan.TURTLE_R) continue;
                int ax = cx > hx ? cx - hx : hx - cx, ay = cy > hy ? cy - hy : hy - cy;
                int d = ax > ay ? ax : ay;
                int hp = Mem.offHeading(cx - hx, cy - hy), pen = hp;
                if (home != null && (cx - home.x) * (cx - home.x) + (cy - home.y) * (cy - home.y)
                        > (cx - mh.x) * (cx - mh.x) + (cy - mh.y) * (cy - mh.y)) pen += 10;
                if (d + pen < bd && (Mem.net == 0 || !Nav.inTowerRange(new MapLocation(cx, cy)))
                        && (nNoWay == 0 || !isNoWay(new MapLocation(cx, cy)))) { bd = d + pen; bx = cx; by = cy; bpen = hp; }
            }
            if (bx >= 0) Mem.turnIfNeeded(bpen, bx - hx, by - hy);
        }
        if (bx >= 0) exT = new MapLocation(bx, by);
        else if (Plan.TURTLE && home != null) exT = new MapLocation(Math.max(0, Math.min(G.W - 1, home.x + G.rand(13) - 6)),
                Math.max(0, Math.min(G.H - 1, home.y + G.rand(13) - 6)));
        else exT = new MapLocation(G.rand(G.W), G.rand(G.H));
        return exT;
    }
}
