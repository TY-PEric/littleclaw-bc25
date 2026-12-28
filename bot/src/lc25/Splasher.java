package lc25;

import battlecode.common.*;

/** Splasher execution: splash where it paints most, move toward the job's target, splash again if not done. */
public class Splasher {
    static void turn() throws GameActionException {
        Unit.start("SPL");
        Jobs.pick();
        G.prof();
        // lc25eh health: as soldiers, a first turn short of bytecodes ends here (the rest ran a round late on old sensing)
        if (G.round == G.spawnRound && Clock.getBytecodesLeft() < 4000) { G.why("wait", null, "spawn turn short of bytecodes"); return; }
        MapLocation t = Jobs.tgt;
        switch (Jobs.job) {
            case Plan.REFILL:
                Micro.goal = null;   // lc25cb: a goal from before the trip is stale when I come back
                if (!Unit.refill(t)) Jobs.set(Plan.EXPLORE, null, "tower gone");
                break;
            case Plan.ATTACK:
                Micro.goal = null;
                Micro.splasherHitTower(t);
                break;
            case Plan.CLEAN:
                Micro.goal = null;
                Micro.splasherCleanRuin(t);
                break;
            default: {
                // lc25ca: walk to where the next splash pays while the action cools down (a splash every 5 turns, a
                // step every turn), splash once in reach. The cooling turns have the bytecodes to look (no splash).
                boolean ready = G.rc.isActionReady() && G.rc.getPaint() >= 50;
                MapLocation g = Micro.goal;
                if (!ready || g == null) g = Micro.splashGoal(7);
                if (g != null) {
                    if (G.here.distanceSquaredTo(g) > 4) Nav.goTo(g);
                } else {
                    // nothing worth a splash in sight: the job's tile unless I am at it (a lone tile that does not
                    // reach the bar kept lc25bk splashers standing), else toward the enemy
                    // lc25cc: once given up, that tile stays given up while it is the job's target: lc25cb went to the
                    // front from within r2 8 of it and back to it from outside, a step each way every turn (60+ turns
                    // on one spot, 3.6 such sways a game, 15k bytecodes a turn from the path restarting)
                    MapLocation f = t;
                    if (f == null || G.here.distanceSquaredTo(f) <= 8 || f.equals(dropped)) {
                        dropped = f;
                        f = front();
                    }
                    if (f != null) Nav.goTo(f);
                }
                // the splash costs about 5500; skip it when the whole-vision counts say no center can reach the bar
                if (ready && Clock.getBytecodesLeft() > 6500 && G.fullScan) {
                    // lc25cb: at the goal with a fresh look and no splash: the goal is stale (painted meanwhile), drop
                    // it so the next turn looks again (lc25ca kept it: ready with a goal never looks again, and the
                    // splasher stood there for good)
                    boolean done = (Mem.net > 0 || Mem.nEmptyNear + 3 * Mem.nEnemyPaint >= 7) && Micro.splash(7);
                    if (done || (g != null && G.here.distanceSquaredTo(g) <= 4)) Micro.goal = null;
                }
                if (!ready) Unit.settle(Micro.goal, 4);
                break;
            }
        }
        // lc25du: next to a tower with paint to spare, fill up with an action not spent on a splash (the champion's
        // splashers draw 23.7 times a game, 12.4 of them a step or two off their way; ours 7.6)
        if (Jobs.job != Plan.REFILL && Clock.getBytecodesLeft() > 1500) Unit.topUp();
        Unit.standOff();   // lc25dq health check 3
        G.prof();
        Comms.unitReport();
    }

    /** lc25ca: where a splasher with nothing worth a splash in sight heads: the nearest known enemy tower (the pathing
     *  stops at the edge of its range, where the front usually is), else the mirror of home */
    static MapLocation dropped;   // lc25cc: the job tile given up as not worth a splash

    static MapLocation front() {
        if (Mem.knownEnemy != null) return Mem.knownEnemy;
        if (G.home != null) return Mem.mirror(G.home);
        return Jobs.exploreTarget();
    }
}
