package lc25;

import battlecode.common.*;

/** Tower execution: shoot (Micro), spawn what Plan asks for, upgrade when Plan says it is rich enough, relay facts. */
public class Tower {
    static int spawned, moppers;
    // v1.12 towers: a dirty free ruin near this tower and no mopper of ours in sight
    static boolean needMopper;
    static int lastMopperFor = -1000;

    static boolean dirtyNear() {
        for (int s = Mem.nRuin; --s >= 0; ) {
            if (Mem.owner[s] != 0 || Mem.dirty[s] == 0 || Mem.info[s] == 0) continue;
            // lc25do contest: not for a ruin on the enemy's half; lc25dp: unless it is our site there (moppers leave the
            // enemy's sites on its half alone and put ours there last)
            if (G.cheb(G.here, Mem.ruin[s]) <= Plan.DIRTY_SPAWN_R && (Mem.ttype[s] == 0 || !Plan.theirHalf(Mem.ruin[s]))) return true;
        }
        return false;
    }

    static void turn() throws GameActionException {
        G.role = "TWR";
        if (G.home == null) G.home = G.here;
        if (Mem.base == null && G.spawnRound <= 1) Mem.base = G.here;   // in1
        if ((G.round + G.id) % 4 == 0) {
            Mem.scan(-1);
            if (G.BIG) Mem.markCells();   // v1.13 expansion: what the tower itself sees
        }
        Mem.senseUnits();
        Comms.read();
        Mem.mirrorRuins();   // v1.12 towers
        Mem.guessTowers();   // fm1
        Micro.towerShoot();
        spawn();
        rebuild();
        UnitType me = G.rc.getType();
        if (me.canUpgradeType() && Plan.upgradeOk(me, G.rc.getMoney()) && G.rc.canUpgradeTower(G.here)) {
            G.rc.upgradeTower(G.here);
            G.why("upgrade", G.here, "to level " + (me.level + 1));
        }
        Comms.towerRelay();
    }

    /** v1.5: an empty level-one tower with an intact pattern, a friendly unit next to it and spare chips blows itself
     *  up; the neighbour completes the same pattern right away (Unit.completeAdjacent): 1000 chips for 500 paint and
     *  full health. The starting level-two towers and upgraded ones are kept. */
    static void rebuild() throws GameActionException {
        UnitType me = G.rc.getType();
        // v1.7: the starting level-two money tower may go too: it has no paint income and sits at 100 paint or less from
        // about round 5 (a rebuild costs it 10 chips a round; the rulebook's bot rebuilt it as well); upgraded towers stay.
        // A money tower has no paint income, so below one soldier's 200 it never spawns again without enemies around.
        boolean startMoney = G.spawnRound <= 1 && me.getBaseType() == UnitType.LEVEL_ONE_MONEY_TOWER && me.level == 2;
        int lim = me.getBaseType() == UnitType.LEVEL_ONE_MONEY_TOWER ? UnitType.SOLDIER.paintCost : Plan.REBUILD_PAINT;
        if ((me.level != 1 && !startMoney) || G.rc.getPaint() >= lim || G.rc.getMoney() < Plan.REBUILD_CHIPS) return;
        RobotInfo[] near = G.rc.senseNearbyRobots(2, G.me);
        boolean helper = false;
        // v1.9 supply: any unit next to it can complete the pattern again (that needs no paint), dry ones included
        for (int k = near.length; --k >= 0; ) if (!near[k].type.isTowerType()) { helper = true; break; }
        if (!helper) return;
        if (Plan.rushNow()) return;
        // v1.9 supply, step 2: enemy soldiers cannot paint over our pattern, so they do not stop a rebuild (the new
        // tower even comes back at full health); a splasher or mopper in sight could break a tile in the gap
        if (Mem.nEnemyUnits > 0) {
            RobotInfo[] foes = G.rc.senseNearbyRobots(-1, G.opp);
            for (int k = foes.length; --k >= 0; ) {
                UnitType ft = foes[k].type;
                if (ft == UnitType.SPLASHER || ft == UnitType.MOPPER) { G.why("rebuild", null, "no: enemy near"); return; }
            }
        }
        UnitType base = me.getBaseType();
        int pat = base == UnitType.LEVEL_ONE_PAINT_TOWER ? Mem.PAT_PAINT : (base == UnitType.LEVEL_ONE_MONEY_TOWER ? Mem.PAT_MONEY : Mem.PAT_DEF);
        MapLocation h = G.here;
        for (int dx = -2; dx <= 2; dx++) {
            for (int dy = -2; dy <= 2; dy++) {
                if (dx == 0 && dy == 0) continue;
                MapLocation l = new MapLocation(h.x + dx, h.y + dy);
                if (!G.rc.canSenseLocation(l)) { G.why("rebuild", l, "no: off map"); return; }
                PaintType p = G.rc.senseMapInfo(l).getPaint();
                boolean sec = ((pat >> ((dx + 2) * 5 + (dy + 2))) & 1) != 0;
                if (p != (sec ? PaintType.ALLY_SECONDARY : PaintType.ALLY_PRIMARY)) { G.why("rebuild", l, "no: tile " + p); return; }
            }
        }
        G.rc.disintegrate();
    }

    /** lc25eo: a unit on the tile (dx, dy) from me stands on our paint that is joined to me */
    static boolean joined(int dx, int dy) throws GameActionException {
        if (!ours(dx, dy)) return false;
        int r2 = dx * dx + dy * dy;
        return r2 == 1 || (r2 == 2 ? ours(dx, 0) || ours(0, dy) : ours(dx / 2, dy / 2));
    }

    static boolean ours(int dx, int dy) throws GameActionException {
        MapLocation l = new MapLocation(G.here.x + dx, G.here.y + dy);
        return G.rc.canSenseLocation(l) && G.rc.senseMapInfo(l).getPaint().isAlly();
    }

    static void spawn() throws GameActionException {
        if (!G.rc.isActionReady()) return;
        needMopper = G.round - lastMopperFor >= Plan.DIRTY_SPAWN_GAP && (!G.BIG || G.round >= 75 || moppers == 0) && dirtyNear()
                && Unit.typeNear(G.here, 20, UnitType.MOPPER) == 0;
        if (Plan.holdSpawn()) { G.why("wait", null, "lean opening"); return; }
        UnitType t = Plan.spawnType(spawned, moppers);
        int chips = G.rc.getMoney(), paint = G.rc.getPaint();
        if (paint < t.paintCost) { G.why("wait", null, "paint " + paint + "<" + t.paintCost); return; }
        int reserve = Plan.chipReserve(paint);
        if (chips < t.moneyCost + reserve) { G.why("wait", null, "chips " + chips + "<" + (t.moneyCost + reserve)); return; }
        MapLocation h = G.here;
        MapLocation aim = Plan.spawnAim();
        MapLocation best = null;
        int bd = 1 << 30;
        for (int dx = -2; dx <= 2; dx++) {
            for (int dy = -2; dy <= 2; dy++) {
                if (dx * dx + dy * dy > 4) continue;
                MapLocation l = new MapLocation(h.x + dx, h.y + dy);
                if (!G.rc.canBuildRobot(t, l)) continue;
                int d = l.distanceSquaredTo(aim) + (G.round > 2 && !joined(dx, dy) ? 100000 : 0);   // lc25eo: born where it hears me
                if (d < bd) { bd = d; best = l; }
            }
        }
        if (best == null || !G.rc.canBuildRobot(t, best)) return;   // ne01
        G.rc.buildRobot(t, best);
        spawned++;
        RobotInfo nr = G.rc.canSenseLocation(best) ? G.rc.senseRobotAtLocation(best) : null;   // ne01
        if (nr != null) { Comms.newId = nr.ID; Comms.newRound = G.round; }
        if (needMopper && t == UnitType.MOPPER) { lastMopperFor = G.round; G.trig[2]++; }
        if (t == UnitType.MOPPER) moppers++;
        G.why("spawn", best, G.tname(t));
    }
}
