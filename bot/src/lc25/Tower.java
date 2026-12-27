package lc25;

import battlecode.common.*;

/** Tower execution: shoot (Micro), spawn what Plan asks for, upgrade when Plan says it is rich enough, relay facts. */
public class Tower {
    static int spawned, moppers;

    static void turn() throws GameActionException {
        G.role = "TWR";
        if (G.home == null) G.home = G.here;
        if ((G.round + G.id) % 4 == 0) Mem.scan(-1);
        Mem.senseUnits();
        Comms.read();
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
        if (me.level != 1 || G.rc.getPaint() >= Plan.REBUILD_PAINT || G.rc.getMoney() < Plan.REBUILD_CHIPS) return;
        if (Mem.nEnemyUnits > 0 || Plan.rushNow()) return;
        RobotInfo[] near = G.rc.senseNearbyRobots(2, G.me);
        boolean helper = false;
        for (int k = near.length; --k >= 0; ) if (!near[k].type.isTowerType() && near[k].paintAmount > 0) { helper = true; break; }
        if (!helper) return;
        UnitType base = me.getBaseType();
        int pat = base == UnitType.LEVEL_ONE_PAINT_TOWER ? Mem.PAT_PAINT : (base == UnitType.LEVEL_ONE_MONEY_TOWER ? Mem.PAT_MONEY : Mem.PAT_DEF);
        MapLocation h = G.here;
        for (int dx = -2; dx <= 2; dx++) {
            for (int dy = -2; dy <= 2; dy++) {
                if (dx == 0 && dy == 0) continue;
                MapLocation l = new MapLocation(h.x + dx, h.y + dy);
                if (!G.rc.canSenseLocation(l)) return;
                PaintType p = G.rc.senseMapInfo(l).getPaint();
                boolean sec = ((pat >> ((dx + 2) * 5 + (dy + 2))) & 1) != 0;
                if (p != (sec ? PaintType.ALLY_SECONDARY : PaintType.ALLY_PRIMARY)) return;
            }
        }
        G.rc.disintegrate();
    }

    static void spawn() throws GameActionException {
        if (!G.rc.isActionReady()) return;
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
                int d = l.distanceSquaredTo(aim);
                if (d < bd) { bd = d; best = l; }
            }
        }
        if (best == null) return;
        G.rc.buildRobot(t, best);
        spawned++;
        if (t == UnitType.MOPPER) moppers++;
        G.why("spawn", best, G.tname(t));
    }
}
