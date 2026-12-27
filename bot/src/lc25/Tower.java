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
        UnitType me = G.rc.getType();
        if (me.canUpgradeType() && Plan.upgradeOk(me, G.rc.getMoney()) && G.rc.canUpgradeTower(G.here)) {
            G.rc.upgradeTower(G.here);
            G.why("upgrade", G.here, "to level " + (me.level + 1));
        }
        Comms.towerRelay();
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
