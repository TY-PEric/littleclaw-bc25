package lc25;

import battlecode.common.*;

/** Every strategy knob in one place. STYLE picks a preset; a sparring bot is this package with another STYLE
 *  (tools/mkstyle.sh copies the package and changes the name and STYLE). Everything below is a compile-time
 *  constant or a pure function of the game state, so the other layers never decide strategy themselves. */
public class Plan {
    static final int STYLE = 0;           // 0 normal, 1 rush, 2 pure economy, 3 turtle, 4 economy then push
    static final boolean RUSH = STYLE == 1, ECO = STYLE == 2, TURTLE = STYLE == 3, LATE = STYLE == 4;
    static final int PUSH_ROUND = 600;    // STYLE 4 switches from economy to rush here

    static boolean rushNow() { return RUSH || (LATE && G.round >= PUSH_ROUND); }
    static boolean ecoNow() { return ECO || (LATE && G.round < PUSH_ROUND); }

    // ---------------- jobs ----------------
    static final int EXPLORE = 0, REFILL = 1, TOWER = 2, SRP = 3, ATTACK = 4, CLEAN = 5, MOP = 6, HUNT = 7,
            PAINT = 8, REPAINT = 9, RING = 10, SCOUT = 11, KEEP = 12;
    static final String[] NAMES = {"explore", "refill", "tower", "srp", "attack", "clean", "mop", "hunt", "paint",
            "repaint", "ring", "scout", "keep"};

    /** what a job is worth to this unit type before distance and crowding */
    static int value(int job, UnitType t) {
        boolean rush = rushNow(), eco = ecoNow();
        switch (job) {
            case TOWER: return rush ? 60 : (eco ? 110 : 100);
            case SRP: return rush ? 0 : (eco ? 110 : 95);   // v1.4 (lc25h): was 75; each active pattern adds 3 per tower per round
            case ATTACK:
                if (eco) return 0;
                if (t == UnitType.SPLASHER) return rush ? 140 : 90;
                return rush ? 150 : 70;
            case CLEAN: return 120;           // enemy paint on a ruin we want (posted by a soldier); v1.12 towers: was 90
            case MOP: return 45;              // any enemy paint in sight
            case HUNT: return TURTLE ? 80 : 60;
            case PAINT: return t == UnitType.SPLASHER ? 35 : 30;
            case REPAINT: return 55;          // splasher over enemy paint
            case RING: return 100;            // v1.9 supply, step 3: paint the money tower ring at home so it can rebuild
            // v1.13 expansion: a third of the soldiers look at unseen cells of our half before painting empty tiles (71%
            // of the free ruins on our half in rounds 100-200 were known to no soldier, 92% of those never seen)
            case SCOUT: return t == UnitType.SOLDIER ? 70 : 0;
            case KEEP: return Keep.hot ? 98 : 60;   // lc25eo: a forge with no soldier by it (Keep.call)
            default: return 0;
        }
    }

    static final int SWITCH = 15;         // a new job must beat the current one by this much (hysteresis)
    /** lc25eo: what a step to the job costs. From round NEAR_FROM on the enemy paint at hand comes before a dirty ruin far away: in
     *  rounds 200-350 our moppers spent 56% of their turns on cleaning ruins and 62% of those walking there, splashers 43%, 64%
     *  of them with the splash ready and not used; an enemy tile taken off anywhere was ours 30 rounds later in 61-70% */
    static final int NEAR_FROM = 120, NEAR_W = 5;

    static int distW(int job) {
        return job == CLEAN && G.round >= NEAR_FROM ? NEAR_W : DIST_W;
    }

    /** lc25eo: soldiers with no job hit enemy towers: from this round, this far, with this much paint and health to start, down to this much paint */
    static final int PUSH_FROM = 150, PUSH_FAR = 30, PUSH_PAINT = 100, PUSH_HP = 150, PUSH_STAY = 10;
    static final int PUSH_IDLE = 3;   // so1: turns with nothing to do before it goes, search for a pattern place through or not

    static final int DIST_W = 2;          // score lost per tile of Chebyshev distance
    static final int CROWD = 25;          // per ally of the same type already at the target
    static final int TURTLE_R = 12;       // turtle: no job farther than this from home
    static final int SEEK_R = 20;         // how far a unit looks in its memory for ruins and enemy towers
    static final int CLEAN_SEEK_R = 30;   // v1.12 towers: how far a mopper looks for a dirty ruin
    static final int DIRTY_SPAWN_R = 12;  // v1.12 towers: a tower spawns a mopper for a dirty free ruin this close
    static final int DIRTY_SPAWN_GAP = 20;

    // timeouts (rounds)
    static final int TOWER_MAX = 150, TOWER_STALL = 40, TOWER_BLOCK = 120;
    static final int DIRTY_WAIT = 3, DIRTY_BLOCK = 20;    // v1.3: was 8 rounds of waiting; v1.12 towers: block was 60
    static final int REACH_STALL = 15;                    // v1.3: no step closer to the ruin in 15 rounds = out of reach
    static final int SRP_MAX = 90, SRP_STALL = 30, SRP_SKIP = 150;
    static final int SRP_MIN_PAINT = 40;   // v1.1: was 100; v1.13: was 70 (a ready-made site needs no paint)
    // v1.4 (lc25h): a finished pattern only pays after 50 rounds intact and the engine switches it off when any of its
    // 25 tiles changes, so finished sites are looked at again after SRP_RECHECK rounds (was 400) and repaired if broken
    static final int SRP_RECHECK = 50;
    static final int SRP_FRONT = 3;        // no new pattern if enemy paint is known this close to the center (v1.13b: was 4, probe tiles)
    static final int CLEAN_MAX = 80, CLEAN_SKIP = 60;
    static final int EXPLORE_MAX = 60;
    static final int SCOUT_MAX = 30, SCOUT_SKIP = 100;   // v1.13 expansion: give up a cell not seen after 30 rounds
    // v1.9 supply, step 3b: the ring waits until the opening is over and chips are idle (lc25r started it at round 5
    // and the third and fourth towers came later)
    static final int RING_MAX = 40, RING_CHIPS = 2000, RING_PAINT = 60, RING_ROUND = 60;

    // ---------------- paint ----------------
    // lc25dq health check 3: paint lost to standing. At the end of every turn the engine takes 1 paint for each ally
    // within r2 2 (2 on enemy paint; towers count). Over r1-600 against the champion our units lost 4639 paint a game
    // that way (0.62 a unit-turn, the champion 0.39), 869 of it next to our own towers (champion 404); they stood still
    // 38% of their turns (champion 18%), and 42 turns a game ended at 0 paint next to our own tower (champion 1).
    // actMin: the paint below which a unit cannot do its work (Micro.paintAny wants 25, a splash 50; moppers mop for
    // free). Below it, with no tower known to hold paint, a soldier or splasher waits at the nearest paint tower instead
    // of taking a job it cannot do (a MoneyTower soldier stood at an empty tile with 22 paint for 265 rounds).
    static int actMin(UnitType t) { return t == UnitType.SOLDIER ? 25 : (t == UnitType.SPLASHER ? 50 : 0); }
    static final int STEP_IN = 30;   // paint in the tower worth stepping next to it for (or what I still want, if less)
    static final int TP_STALE = 45;   // ne01
    static final int WAIT_R2 = 8;    // waiting for a tower to fill: within r2 8 of it, where no ally touches me
    static int refillLo(UnitType t) { return t == UnitType.SOLDIER ? 40 : (t == UnitType.MOPPER ? 25 : 60); }
    static int refillHi(UnitType t) { return t == UnitType.SOLDIER ? 150 : (t == UnitType.MOPPER ? 80 : 250); }
    static int towerMinPaint(UnitType t) { return t == UnitType.SOLDIER ? 60 : (t == UnitType.MOPPER ? 40 : 100); }

    /** may this unit start on an enemy tower of type tt (0 paint, 1 money, 2 defense)? */
    static boolean attackOk(UnitType t, int tt, MapLocation tower) {
        if (ecoNow() || tt == 2) return false;
        if (TURTLE && G.home != null && G.cheb(G.home, tower) > TURTLE_R) return false;
        int hp = G.rc.getHealth(), paint = G.rc.getPaint();
        if (t == UnitType.SPLASHER) return hp > 90 && paint >= 50;
        if (t != UnitType.SOLDIER) return false;
        if (rushNow()) return hp >= 100 && paint >= 30;
        return hp >= 150 && paint >= 60 && (G.round >= PUSH_FROM || Unit.alliesNear(tower, 25) >= 1);   // so1
    }

    static int retreatHp(UnitType t) { return t == UnitType.SPLASHER ? 60 : (rushNow() ? 50 : 80); }

    /** message priority for a ruin fact: enemy towers and blocked ruins first */
    static int reportPri(int owner, int dirty) {
        if (owner == 2 || dirty != 0) return 3;
        return owner == 0 ? 2 : 1;
    }

    // ---------------- towers ----------------
    static boolean threat() { return Mem.nEnemyUnits >= (TURTLE ? 1 : 3); }

    static final int THIN_BIG = 200, THIN_MID = 150;
    static final int LATE_MOP = 6;       // pe1: late towers: at most one mopper in this many units
    static final int LATE_SOL = 5;       // so1: late towers make soldiers (2 units of 5) while fewer than this are in sight
    static final int STEP_FROM = 60;     // units born after this round step off at once
    static final int FAR_SKIP = 60;      // rounds a ruin or tower is left alone after I came no nearer to it, or found nothing to do there
    static final int GUESS_FROM = 100, GUESS_OLD = 60;   // fm1: from this round the copies of our towers' ruins count as enemy towers
    static final int FRONT_FROM = 100;   // a splasher without a job goes to the front from this round
    /** lc25eo: late units. A unit standing next to our own costs both a paint a turn, a fifth of all paint we put into units in rounds 200-300 (the
     *  champion an eighth), and nearly half of our soldiers have nothing to do by then: splashers, and the others only where few are about */
    static UnitType lateType(int spawned, int moppers) {
        int s = 0, m = 0, paint = G.rc.getPaint();
        RobotInfo[] rs = Mem.robots;
        for (int k = rs.length; --k >= 0; ) {
            RobotInfo r = rs[k];
            if (r.team != G.me) continue;
            if (r.type == UnitType.SOLDIER) s++;
            else if (r.type == UnitType.MOPPER) m++;
        }
        // pe1: by now paint is short, not chips (no tower with 300 paint in 41-72% of the rounds with the chips for a unit). Moppers took 23% of the paint for 1.9 tiles
        // a round; splashers turn an enemy tile into ours for a third of that. A mopper only where enemies are about and none of ours is, one unit of LATE_MOP at most
        if ((Mem.nEnemyUnits > 0 || Mem.nEnemyPaint >= 4) && moppers * LATE_MOP <= spawned && m < 1) return UnitType.MOPPER;
        int k5 = (spawned + G.id) % 5;
        UnitType t = k5 == 0 && s < 2 || (k5 == 0 || k5 == 3) && s < LATE_SOL ? UnitType.SOLDIER : UnitType.SPLASHER;   // so1
        // a money or defense tower makes no paint: what it has left goes into what it can pay for
        if (paint < t.paintCost && G.rc.getType().paintPerTurn == 0) t = paint >= 200 && s < 3 ? UnitType.SOLDIER : UnitType.SPLASHER;   // pe1: what is left stays for units that come by
        return t;
    }

    static UnitType spawnType(int spawned, int moppers) {
        if (spawned < 2 && G.spawnRound <= 1) return UnitType.SOLDIER;   // lc25eo: four soldiers first, whatever paint is about
        if (Tower.needMopper) return UnitType.MOPPER;   // v1.12 towers
        if (G.round >= (G.BIG ? THIN_BIG : THIN_MID) && !rushNow() && !ecoNow() && !TURTLE) return lateType(spawned, moppers);
        // lc25eo big maps: before round 75 soldiers, whatever is in sight: 300 chips are a third of a tower
        if ((Mem.nEnemyUnits > 0 || Mem.nEnemyPaint >= 4) && moppers * (G.round >= 60 ? LATE_MOP : 3) <= spawned && (!G.BIG || G.round >= 75)) return UnitType.MOPPER;   // pe1
        if (spawned < 2 && G.round < 50) return UnitType.SOLDIER;
        spawned += G.id;   // v1.5: rebuilt towers restart their counters; the id keeps the cycle mixed
        if (rushNow()) {
            if (LATE) return spawned % 3 == 2 ? UnitType.SOLDIER : UnitType.SPLASHER;
            return spawned % 5 == 4 ? UnitType.MOPPER : UnitType.SOLDIER;
        }
        if (ecoNow()) return spawned % 6 == 5 ? UnitType.MOPPER : (spawned % 6 == 3 ? UnitType.SPLASHER : UnitType.SOLDIER);
        if (TURTLE) {
            switch (spawned % 4) {
                case 1: return UnitType.MOPPER;
                case 2: return UnitType.SPLASHER;
                default: return UnitType.SOLDIER;
            }
        }
        // v1.1: splashers from the fifth unit on (they cover about 3.8 paint per tile against 5 for a soldier, 13 tiles a splash)
        if (G.round < 60) {
            int k = spawned % 4;
            return k == 3 && !G.BIG ? UnitType.MOPPER : UnitType.SOLDIER;
        }
        int k5 = spawned % 5;
        // lc25eo: on medium maps 3.9 of 8.5 soldiers have no job at round 120, 6.6 of 14.2 at round 200
        if (G.round < (G.BIG ? BUILD_UNTIL : MIX_FROM)) return k5 == 1 || k5 == 3 ? UnitType.SPLASHER : UnitType.SOLDIER;   // pe1: no mopper in the cycle
        switch (k5) {
            case 1: case 3: return UnitType.SPLASHER;
            default: return UnitType.SOLDIER;   // pe1: no mopper in the cycle
        }
    }

    // v1.10 opening module: Kragle and the champion spawn 4 soldiers in rounds 1-5 and nothing more until a median round
    // 60-80, and put the chips into towers 3-6 (Kragle r18/30/57/88, champion r24/33/48/70). We spawned 5 soldiers and a
    // mopper by round 10 and 7+1 by round 30; our towers 4-6 came at r48-55/71-89/109-122 with chips at 725-1070.
    static final int LEAN_END = 60, LEAN_TOWERS = 6;
    /** opening: each starting tower spawns two units, new towers none, until LEAN_END or LEAN_TOWERS towers, unless an
     *  enemy unit is in the tower's sight */
    static boolean holdSpawn() {
        // third version: enemy paint in the tower's sight means moppers (spawnType makes them); on SandyBeach the
        // hold kept them back, no ruin got clean and the second version never built a third tower
        if (!lean() || Mem.nEnemyUnits > 0 || Mem.nEnemyPaint >= 4 || Tower.needMopper) return false;
        // second version: our four soldiers did not turn the chips into towers fast enough (2000+ idle from round 20
        // to 60 in the smoke games), so idle chips buy another soldier
        if (G.rc.getMoney() >= (G.BIG ? 1250 : LEAN_IDLE_CHIPS)) return false;
        return G.spawnRound > 1 || Tower.spawned >= 2;
    }
    static final int LEAN_IDLE_CHIPS = 2200;
    /** the opening window: soldiers paint tower patterns only (the champion's soldiers made 138 paint actions inside ruin
     *  squares and 8 elsewhere in rounds 1-60; ours 102 and 55 even with the spawn hold) */
    static boolean lean() {
        int n = G.rc.getNumberTowers();
        // third version: no new tower by LEAN_GIVEUP means the plan does not work on this map, play as before
        return !rushNow() && G.round < (G.BIG ? 80 : LEAN_END) && n < (G.BIG ? 8 : LEAN_TOWERS) && (n > 2 || G.round < LEAN_GIVEUP);
    }
    static final int LEAN_GIVEUP = 30;
    /** v1.10 opening module: a soldier takes the nearest free ruin (within this many steps) that no soldier of ours it
     *  can see is closer to; we had 3-4 soldiers painting each tower, Kragle and the champion 1-2 */
    static final int SPREAD_R = 30;
    /** lc25dd: a ruin we already marked counts as this many steps nearer when a soldier picks its free ruin (r100, our
     *  half: 0.83 ruins a game had our paint and nobody on them) */
    static final int STARTED_NEARER = 6;

    /** lc25el claims: rounds a claimed ruin stays taken past the claimant's arrival (walk back for paint included), for
     *  soldiers that do not see it; a soldier that would be there CLAIM_FIRST rounds sooner takes it anyway */
    static final int CLAIM_WORK = 45, CLAIM_FIRST = 8;
    /** lc25el: a ruin fact that changed in the last NEWS rounds is told before the older ones (a new tower of ours had the
     *  lowest priority, so towers out of reach of its broadcast went on sending new soldiers there) */
    static final int NEWS = 40;

    // lc25do contest module: the middle ruins. lc25dn against the champion (24 games): of the ~3.8 ruins a side has
    // towards the middle of its own half, at round 150 we held 1.3 and the champion 0.6 of them, the champion 1.8 of
    // its own and we 0.2. Free ruins the enemy had painted most of (6+ tiles, more than ours) and had not finished
    // after 10 rounds: where our moppers had cleared a tile of it in those 10 rounds, the enemy finished it within
    // 70 rounds 2 of 12 times on our half and 0 of 3 in the middle; where nobody had, 23 of 38 and 26 of 34. But 31%
    // of our moppers' cleaning turns were on the enemy's half (where it finished 130 of 138 anyway) and soldiers never
    // went to such ruins (dirty). A soldier's paint on an empty tile of the 5x5 cannot be painted over: the enemy
    // needs a mopper before it can finish. So: soldiers take enemy-started ruins on our half and the middle as tower
    // jobs (they paint every empty tile, then post it for a mopper as before), passing soldiers paint the empty
    // tiles of any enemy-started 5x5 first, and moppers and towers put our half and the middle first.
    /** a dirty ruin a soldier may take counts as this many steps farther than a clean one */
    static final int CONTEST_FARTHER = 4;
    /** a mopper counts a dirty ruin on the enemy's half as this many steps farther; lc25dp: and leaves the enemy's own
     *  sites there alone (Mem.ttype 1 on a free ruin: the enemy has more tiles of the 5x5 than we have). lc25do kept
     *  31% of the cleaning turns on the enemy's half: the closer dirty ruins of a mopper at the front were mostly the
     *  enemy's sites there (6.7 a game, against 1.8 on our half) */
    static final int THEIR_HALF_FARTHER = 12;

    /** lc25dp: l is on the enemy's half: beyond the mirror line of the centre of our known towers (the perpendicular
     *  bisector of that centre c and mirror(c)) by more than (W + H) / 40 tiles. lc25do compared |l - home| with
     *  |l - mirror(home)| and missed 40% of its moppers' cleaning turns at ruins past 0.55 of the way to the enemy's
     *  start (their home was a tower near the middle or past it); measured on those turns, this test catches 93%.
     *  Recomputed every 10 rounds (a pass over the ruin table). */
    static boolean theirHalf(MapLocation l) {
        if (halfRound < 0 || G.round - halfRound >= 10) {
            halfRound = G.round;
            int sx = 0, sy = 0, n = 0;
            for (int s = Mem.nRuin; --s >= 0; ) {
                if (Mem.owner[s] != 1) continue;
                MapLocation r = Mem.ruin[s];
                sx += r.x; sy += r.y; n++;
            }
            MapLocation c = n > 0 ? new MapLocation(sx / n, sy / n) : G.home;
            halfOk = false;
            if (c != null) {
                MapLocation m = Mem.mirror(c);
                hvx = c.x - m.x; hvy = c.y - m.y; hsx = c.x + m.x; hsy = c.y + m.y;
                int mg = (G.W + G.H) / 40;
                halfThr = 4L * mg * mg * (hvx * hvx + hvy * hvy);
                halfOk = hvx != 0 || hvy != 0;
            }
        }
        if (!halfOk) return false;
        long dot = (long) (2 * l.x - hsx) * hvx + (long) (2 * l.y - hsy) * hvy;   // 2 (l - midpoint) . (c - mirror(c))
        return dot < 0 && dot * dot > halfThr;
    }
    static int halfRound = -1, hvx, hvy, hsx, hsy;
    static long halfThr;
    static boolean halfOk;

    /** chips a tower keeps back so soldiers can finish towers (1000 each) */
    static int chipReserve(int towerPaint) {
        if (rushNow() || towerPaint >= 900) return 0;   // ne05
        // v1.6 (economy group 3): from the third unit of each tower on, keep the next tower's 1000 also in the opening
        // (we spent the 2500 starting chips on about nine soldiers by round 15, finished patterns waited 20 rounds)
        return ((G.round > 60 || Tower.spawned >= 2) && G.rc.getNumberTowers() < 25) ? 1000 : 0;
    }

    static final int UPGRADE_CHIPS = ECO ? 4000 : 7000;
    /** economy group v1.1: paint is what runs out (towers wait for paint, chips pile up), so a paint tower upgrades
     *  as soon as the chips cover the upgrade plus the reserve for the next tower; others only from real surplus */
    static final int UPGRADE_SURPLUS = 3000;

    static boolean upgradeOk(UnitType t, int chips) {
        int cost = t.getNextLevel().moneyCost;
        int reserve = (G.round > 60 && G.rc.getNumberTowers() < 25) ? 1000 : 0;
        if (rushNow()) return chips >= cost + reserve + UPGRADE_SURPLUS;
        // lc25da economy: a paint tower turns idle chips into paint (5 more a round per level, and 500 more health):
        // upgrade once the chips also cover the next tower and a rebuild. lc25cc never upgraded (7000 floor, chips
        // median 1100-1500); the champion upgraded 5.3 times in rounds 101-300.
        // lc25eo: from round 150 on without the rebuild's 2000 on top: in the games lost on medium maps 2600-3200 chips lay idle at
        // rounds 200-250 (the champion's 1500-1700), and it upgrades 1-3 towers every 50 rounds, we 0.1-0.9
        if (t.getBaseType() == UnitType.LEVEL_ONE_PAINT_TOWER) return chips >= cost + reserve + (G.round < 150 ? REBUILD_CHIPS : 0) && (G.round < 150 || Mem.nEnemyUnits == 0);
        return chips >= Math.max(UPGRADE_CHIPS, cost + reserve + UPGRADE_SURPLUS);
    }

    /** v1.5: rebuild an empty level-one tower when the chips cover the rebuild and still leave the next tower's 1000 */
    static final int REBUILD_CHIPS = 2000, REBUILD_PAINT = 100;

    /** defense module: a ruin is in danger when enemy units are in sight or enemy paint lies within r^2 20 of it.
     *  Measured on lc25ad vs the champion (75 games, 656 towers built after round 1): towers built with an enemy unit
     *  within r^2 20 were destroyed within 100 rounds 38% of the time (2+ units 66%), with 4+ enemy paint tiles 38%
     *  (10+ 62%), with neither 13%. A defense tower has twice the health (2000), r^2 16 range against r^2 9 (the
     *  soldiers that take our towers kite at r^2 9) and 40+20 damage against 20+10, and pays 20 chips a hit. */
    /** lc25dk: DANGER_UNITS 1 -> 2, and the front rule is gone (towerType). lc25dd against the champion built 2.9
     *  defense towers a game (the champion 0.5) and they took the slots of paint towers: paint towers standing at r200
     *  1.5 against 3.1 (towers 6-11: ours P14 M33 D39, the champion's P39 M54 D6). The 69 defense towers took 3 damage
     *  each on average in r1-300 and killed 1.1 units each; 36 of them had no enemy unit and under 4 enemy paint
     *  tiles within r^2 20 when built, and money towers built like that were destroyed within 100 rounds 6% of the
     *  time (10 of 175), front ones (|P - mirror(P)| under 0.4) 10%. With 2+ enemy units at the build 5 of 8 fell, with
     *  4-9 enemy paint tiles 3 of 12, with 1 unit 2 of 17. The champion builds 29 paint towers on the front and loses 2. */
    /** lc25dl: DANGER_PAINT 4 -> 10. lc25dk still marked 42 defense towers in the 24 champion games; by what the marker
     *  saw (true units within r^2 20 of it, true enemy paint within r^2 20 of the ruin): 16 with 2+ units, 11 with 10+
     *  enemy paint, 15 with under 2 units and under 10 enemy paint (enemy paint in memory that was ours again by then).
     *  Towers built at 10+ enemy paint: our paint towers lost 3 of 3, money 1 of 3, defense 0 of 4. */
    static final int DANGER_PAINT = 10, DANGER_MIN_TOWERS = 4, DANGER_UNITS = 2;

    static boolean danger(MapLocation ru) {
        if (Mem.nEnemyUnits >= DANGER_UNITS) return true;
        int n = 0, sh = ru.x - 4;   // lc25el: by the bit rows, 250 bytecodes in place of 2000
        for (int y = ru.y > 4 ? ru.y - 4 : 0, y1 = ru.y + 4 < G.H ? ru.y + 4 : G.H - 1; y <= y1; y++) {
            long r = Mem.bbE[y];
            if (r != 0) n += Integer.bitCount((int) (sh >= 0 ? r >>> sh : r << -sh) & Mem.VIS[y - ru.y + 4]);
        }
        return n >= DANGER_PAINT;
    }

    /** defense module v2: a ruin near the mirror line is a front ruin. g = |P - mirror(P)| over the largest such
     *  distance on this map; every symmetry still possible must put it under FRONT_G. On lc25ad vs the champion,
     *  towers with |P - M(P)| under 0.6 of the start tower's were destroyed within 100 rounds 35% of the time
     *  (194 of 656 towers, half of all losses), 0.6-0.8 20%, farther 10-12%. */
    static final double FRONT_G = 0.4;

    static boolean front(MapLocation ru) {
        int sy = Mem.sym, w1 = G.W - 1, h1 = G.H - 1;
        if ((sy & 1) != 0) {
            int dx = w1 - 2 * ru.x, dy = h1 - 2 * ru.y;
            if (dx * dx + dy * dy >= FRONT_G * FRONT_G * (w1 * w1 + h1 * h1)) return false;
        }
        if ((sy & 2) != 0) {
            int dx = w1 - 2 * ru.x;
            if (dx * dx >= FRONT_G * FRONT_G * w1 * w1) return false;
        }
        if ((sy & 4) != 0) {
            int dy = h1 - 2 * ru.y;
            if (dy * dy >= FRONT_G * FRONT_G * h1 * h1) return false;
        }
        return true;
    }

    /** n: towers standing (the defense rules as before); the mix counts our marked free ruins too (Mem.countPlanned) */
    static UnitType towerType(int n, MapLocation ru) {
        if (!rushNow() && n >= DANGER_MIN_TOWERS && danger(ru)) return UnitType.LEVEL_ONE_DEFENSE_TOWER;   // lc25dk: no front rule
        if (threat() && n >= (TURTLE ? 3 : 6)) return UnitType.LEVEL_ONE_DEFENSE_TOWER;
        int money = Mem.countTowers(1, 1), paintT = Mem.countTowers(1, 0);
        if (rushNow()) return paintT <= money ? UnitType.LEVEL_ONE_PAINT_TOWER : UnitType.LEVEL_ONE_MONEY_TOWER;
        Mem.countPlanned(ru);
        return paintNext(n + Mem.plM + Mem.plP + Mem.plD, money + Mem.plM, paintT + Mem.plP)
                ? UnitType.LEVEL_ONE_PAINT_TOWER : UnitType.LEVEL_ONE_MONEY_TOWER;
    }

    /** lc25da economy: the first four new towers are money towers (early paint is the 500 every new tower brings), then
     *  whichever is short: paint towers up to two thirds of the money towers. v1.5 cycled money, money, money, money,
     *  paint, paint, money by the tower count at marking time; towers marked together all saw a low count, so towers
     *  5-8 came out money or defense (lc25cc vs the champion: 1 new paint tower in 24 games by tower 7, the champion 12)
     *  and we had 1.8 paint towers at round 200 against 3.8. Each paint tower also takes 3 more a round per pattern. */
    static boolean paintNext(int n, int money, int paintT) {
        return n >= PAINT_FROM && 3 * paintT < 2 * money;
    }
    static final int PAINT_FROM = 6;   // towers standing before the first new paint tower

    /** lc25da: the pattern an empty tile in a free ruin's 5x5 is painted for ahead of marking (the next tower's type
     *  without the danger and front checks, which read 69 tiles); cached for the round */
    static int expRound = -100, expTy;
    static int expectType() {
        if (G.round - expRound >= 8) {
            expRound = G.round;
            Mem.countPlanned(null);
            expTy = paintNext(G.rc.getNumberTowers() + Mem.plM + Mem.plP + Mem.plD, Mem.countTowers(1, 1) + Mem.plM,
                    Mem.countTowers(1, 0) + Mem.plP) ? 0 : 1;
        }
        return expTy;
    }

    /** lc25db: our paint towers as this unit knows them, recounted every 8 rounds */
    static int ptRound = -100, ptCount;
    static int paintTowers() {
        if (G.round - ptRound >= 8) { ptRound = G.round; ptCount = Mem.countTowers(1, 0); }
        return ptCount;
    }
    /** lc25db: patterns off the 4-grid cost repaints and pay 3 a round per paint tower: only with this many.
     *  lc25dk: 3 -> 2, with the paint towers that used to be defense towers; at 3 the off-grid search almost never ran
     *  (lc25dd vs the champion: paint towers standing 1.5 at r200; grid sites on our half at r150 2.3 a game, any centre
     *  44.6; patterns done r101-200 2.3 a game against the champion's 6.5) */
    /** lc25dm: 2 -> 1, with sites over our towers' rings allowed off the grid: a pattern pays 3 chips a round per money
     *  tower as well, and next to our towers it is inside our area and close to where units refill */
    static final int SRP_FREE_PAINT_TOWERS = 1;
    /** lc25ek build economy: until this round three of five spawns are soldiers (one splasher, one mopper) */
    static final int BUILD_UNTIL = 200, MIX_FROM = 100;
    /** lc25ek build economy: from this round a soldier without a tower job looks for pattern sites anywhere within
     *  SRP_REACH (off the 4-grid within SRP_REACH_OFF), over our money towers' rings too; SRP_PAIR: at most this many other soldiers of ours at a site */
    static final int SRP_FREE_ROUND = 40, SRP_REACH = 10, SRP_REACH_OFF = 8, SRP_PAIR = 1;
    /** lc25el: a pattern begun by one of ours (centre marked) counts as SRP_BEGUN steps nearer; after a search that found
     *  nothing the soldier rests SRP_REST rounds or 3 steps */
    static final int SRP_BEGUN = 4, SRP_REST = 8;

    /** lc25el ground paint waits. Both sides hand their soldiers the same paint by round 200 and get as many soldier turns
     *  out of it, but on big maps in rounds 61-200 ours put 232 paint actions on plain ground against the champion's 119,
     *  moved on 39% of their turns in r61-100 (champion 82%) and had seen 36% of the map by r100 (50%): of 7.6 free clean
     *  ruins on our half with nobody on them, 6.4 had never been in any unit's sight. A ground tile brings nothing back; a
     *  tower's 120 paint brings 500, a pattern's 125 brings 3 a round to every tower. So until GROUND_BIG (maps of 2100+
     *  tiles) or GROUND_MID (1001+) a soldier paints plain ground only with a tower's worth and a walk's in hand, and goes
     *  looking for ruins instead */
    static final int GROUND_BIG = 90, GROUND_MID = 85;   // ne01
    static int groundRound = -1;
    static boolean groundOk(int paint) {
        if (G.type != UnitType.SOLDIER) return true;   // ne01
        if (Jobs.job == Plan.REFILL) return false;
        if (groundRound < 0) {
            int a = G.W * G.H;
            groundRound = a >= 2100 ? GROUND_BIG : (a > 1000 ? GROUND_MID : 0);
        }
        if (G.round >= groundRound) return true;   // ne01
        boolean onTower = Jobs.job == Plan.TOWER;
        if (Mem.richTowerD <= 14) return paint >= (onTower ? 110 : 55);
        if (Mem.richTowerD <= 22) return paint >= (onTower ? 130 : 85);
        return paint >= (G.BIG ? 135 : 105);
    }
    static boolean leanGroundOk(int paint) {
        if (Jobs.job == Plan.REFILL) return false;
        if (Jobs.job == Plan.TOWER) return paint >= (G.BIG ? 160 : 145);
        if (Mem.richTowerD <= 10) return paint >= 115;
        return paint >= (G.BIG ? 150 : 135);
    }

    /** where a new unit is placed: the tile nearest the map center (rush: nearest the enemy's mirror of home) */
    static MapLocation spawnAim() {
        if (rushNow() && G.home != null) return Mem.mirror(G.home);
        return new MapLocation(G.W / 2, G.H / 2);
    }
}
