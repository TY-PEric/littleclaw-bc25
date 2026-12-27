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
            default:
                // move first, then one splash from wherever we stand (a splasher can act every 5 turns or so)
                if (G.here.distanceSquaredTo(t) > 2) Nav.goTo(t);
                // the splash costs about 5500; skip it when the whole-vision counts say no center can reach the bar
                if (Clock.getBytecodesLeft() > 6500 && G.fullScan
                        && (Mem.net > 0 || Mem.nEmptyNear + 3 * Mem.nEnemyPaint >= 7)) Micro.splash(7);
                break;
        }
        G.prof();
        Comms.unitReport();
    }
}
