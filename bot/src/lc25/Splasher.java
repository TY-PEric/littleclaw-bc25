package lc25;

import battlecode.common.*;

/** Splasher execution: splash where it paints most, move toward the job's target, splash again if not done. */
public class Splasher {
    static void turn() throws GameActionException {
        Unit.start("SPL");
        Jobs.pick();
        G.prof();
        MapLocation t = Jobs.tgt;
        switch (Jobs.job) {
            case Plan.REFILL:
                if (!Unit.refill(t)) Jobs.set(Plan.EXPLORE, null, "tower gone");
                break;
            case Plan.ATTACK:
                Micro.splasherHitTower(t);
                break;
            case Plan.CLEAN:
                Micro.splasherCleanRuin(t);
                break;
            default: {
                // lc25: walk to where the next splash pays while the action cools down (a splash every 5 turns, a
                // step every turn), splash once in reach. The cooling turns have the bytecodes to look (no splash).
                boolean ready = G.rc.isActionReady() && G.rc.getPaint() >= 50;
                MapLocation g = Micro.goal;
                if (!ready || g == null) g = Micro.splashGoal(7);
                if (g != null) {
                    if (G.here.distanceSquaredTo(g) > 4) Nav.goTo(g);
                } else {
                    // nothing worth a splash in sight: the job's tile unless I am at it (a lone tile that does not
                    // reach the bar kept lc25bk splashers standing), else toward the enemy
                    MapLocation f = t;
                    if (f == null || G.here.distanceSquaredTo(f) <= 8) f = front();
                    if (f != null) Nav.goTo(f);
                }
                // the splash costs about 5500; skip it when the whole-vision counts say no center can reach the bar
                if (ready && Clock.getBytecodesLeft() > 6500 && G.fullScan
                        && (Mem.net > 0 || Mem.nEmptyNear + 3 * Mem.nEnemyPaint >= 7)) {
                    if (Micro.splash(7) || (g != null && G.here.distanceSquaredTo(g) <= 4)) Micro.goal = null;
                }
                if (!ready) Unit.settle(Micro.goal, 4);
                break;
            }
        }
        G.prof();
        Comms.unitReport();
    }

    /** lc25: where a splasher with nothing worth a splash in sight heads: the nearest known enemy tower (the pathing
     *  stops at the edge of its range, where the front usually is), else the mirror of home */
    static MapLocation front() {
        if (Mem.knownEnemy != null) return Mem.knownEnemy;
        if (G.home != null) return Mem.mirror(G.home);
        return Jobs.exploreTarget();
    }
}
