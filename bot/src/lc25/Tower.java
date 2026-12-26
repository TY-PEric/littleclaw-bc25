package lc25;

import battlecode.common.*;

/** Towers: shoot (single target + area), spawn units on a simple schedule with a chip reserve for new towers,
 *  upgrade when rich, relay facts. */
public class Tower {
    static int spawned, soldiers, splashers, moppers;

    static void turn() throws GameActionException {
        G.role = "TWR";
        if (G.home == null) G.home = G.here;
        if (G.round == G.spawnRound || (G.round + G.id) % 4 == 0) Mem.scan();
        Mem.senseUnits();
        Comms.read();
        shoot();
        spawn();
        if (G.rc.getMoney() >= 7000 && G.rc.canUpgradeTower(G.here)) {
            G.rc.upgradeTower(G.here);
            G.why("upgrade", G.here, "chips>=7000");
        }
        Comms.towerSend();
    }

    static void shoot() throws GameActionException {
        RobotInfo[] rs = Mem.robots;
        RobotInfo best = null;
        int bs = 1 << 30;
        boolean any = false;
        for (int k = rs.length; --k >= 0; ) {
            RobotInfo r = rs[k];
            if (r.team == G.me) continue;
            if (!G.rc.canAttack(r.location)) continue;
            any = true;
            int s = r.health * 4 + (r.type == UnitType.MOPPER ? 200 : 0);
            if (s < bs) { bs = s; best = r; }
        }
        if (best != null) G.rc.attack(best.location);
        if (any && G.rc.canAttack(null)) G.rc.attack(null);
    }

    static UnitType choose() {
        int r = G.round;
        if (Mem.nEnemyUnits > 0 || Mem.nEnemyPaint >= 4) {
            if (moppers * 3 <= spawned) return UnitType.MOPPER;
        }
        if (spawned < 2) return UnitType.SOLDIER;
        if (r < 120) return (spawned % 4 == 3) ? UnitType.MOPPER : UnitType.SOLDIER;
        switch (spawned % 5) {
            case 0: return UnitType.SOLDIER;
            case 1: return UnitType.SPLASHER;
            case 2: return UnitType.MOPPER;
            case 3: return UnitType.SPLASHER;
            default: return UnitType.SOLDIER;
        }
    }

    static void spawn() throws GameActionException {
        if (!G.rc.isActionReady()) return;
        UnitType t = choose();
        int chips = G.rc.getMoney(), paint = G.rc.getPaint();
        if (paint < t.paintCost) { G.why("wait", null, "paint " + paint + "<" + t.paintCost); return; }
        int reserve = (G.round > 60 && G.rc.getNumberTowers() < 25) ? 1000 : 0;
        if (paint >= 900) reserve = 0;
        if (chips < t.moneyCost + reserve) { G.why("wait", null, "chips " + chips + "<" + (t.moneyCost + reserve)); return; }
        MapLocation h = G.here;
        MapLocation c = new MapLocation(G.W / 2, G.H / 2);
        MapLocation best = null;
        int bd = 1 << 30;
        for (int dx = -2; dx <= 2; dx++) {
            for (int dy = -2; dy <= 2; dy++) {
                if (dx * dx + dy * dy > 4) continue;
                MapLocation l = new MapLocation(h.x + dx, h.y + dy);
                if (!G.rc.canBuildRobot(t, l)) continue;
                int d = l.distanceSquaredTo(c);
                if (d < bd) { bd = d; best = l; }
            }
        }
        if (best == null) return;
        G.rc.buildRobot(t, best);
        spawned++;
        if (t == UnitType.SOLDIER) soldiers++;
        else if (t == UnitType.SPLASHER) splashers++;
        else moppers++;
        G.why("spawn", best, G.tname(t));
    }
}
