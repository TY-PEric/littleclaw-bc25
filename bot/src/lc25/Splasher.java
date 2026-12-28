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
        if (Jobs.job != Plan.REFILL && Jobs.job != Plan.ATTACK && G.rc.getPaint() < 220) Unit.topUp(true);   // ne01
        MapLocation t = Jobs.tgt;
        // lc25eo: the job only says where to go when nothing near is worth a splash (Aim)
        if (Jobs.job == Plan.REFILL) {
            Aim.goal = null;
            if (G.fullScan) Aim.onTrip(t);
            if (!Unit.refill(t)) Jobs.set(Plan.EXPLORE, null, "tower gone");
        } else if (G.fullScan && Clock.getBytecodesLeft() > 7000 && Aim.work()) {   // ne05
            Jobs.rgT = null;   // the reach guard and the clock of the job wait meanwhile
            Jobs.since++;
            Aim.near = 0;
        } else travel(t);
        Micro.goal = Aim.goal;
        // lc25du: next to a tower with paint to spare, fill up with an action not spent on a splash (the champion's
        // splashers draw 23.7 times a game, 12.4 of them a step or two off their way; ours 7.6)
        if (Jobs.job != Plan.REFILL && Clock.getBytecodesLeft() > 1500) Unit.topUp(false);   // ne01
        Unit.standOff();   // lc25dq health check 3
        G.prof();
        Comms.unitReport();
    }

    /** nothing worth a splash in sight: empty ground if there is much of it, else to the job's target, from there to the front */
    static void travel(MapLocation t) throws GameActionException {
        if (Mem.nEmptyNear >= 9 && G.fullScan && G.rc.getPaint() >= 50 && Clock.getBytecodesLeft() > 7000) {   // ne05
            MapLocation g = Micro.splashGoal(9);
            if (g != null) {
                if (G.here.distanceSquaredTo(g) > 4) Nav.goTo(g);
                if (G.rc.isActionReady() && Clock.getBytecodesLeft() > 4500) Micro.splash(9);   // ne05
                return;
            }
        }
        if (t != null && Jobs.job == Plan.CLEAN && G.cheb(G.here, t) <= 3) {
            int s = Mem.slotAt(t);
            if (Aim.cleaned(t)) {
                if (s >= 0) Mem.setDirty(s, 0, G.round);
                Jobs.set(Plan.EXPLORE, null, "ruin cleaned");
            } else if (++Aim.near > 2) {   // what is left lies next to our own secondary paint: for the moppers
                Aim.near = 0;
                if (s >= 0) Jobs.skipClean[s] = G.round + Plan.CLEAN_SKIP;
                Jobs.set(Plan.EXPLORE, null, "nothing to splash here");
            }
        }
        // our paint all around an enemy tower: shoot at it
        if (t != null && Jobs.job == Plan.ATTACK && G.here.distanceSquaredTo(t) <= 25) { Micro.splasherHitTower(t); return; }
        // lc25cc: once given up, that tile stays given up while it is the job's target: lc25cb went to the front from
        // within r2 8 of it and back to it from outside, a step each way every turn
        MapLocation f = t;
        if (f == null || G.here.distanceSquaredTo(f) <= 8 || f.equals(dropped)) {
            dropped = f;
            f = G.round >= Plan.FRONT_FROM ? toFront() : null;
            if (f == null) f = front();
        }
        if (f != null) Nav.goTo(f);
    }

    /** lc25ca: where a splasher with nothing worth a splash in sight heads: the nearest known enemy tower (the pathing
     *  stops at the edge of its range, where the front usually is), else the mirror of home */
    static MapLocation dropped;   // lc25cc: the job tile given up as not worth a splash

    static MapLocation ft;       // where a splasher without a job goes: an enemy tower, or across from the tower I was born at
    static int ftBest, ftR, ftNear;   // the nearest I got, when, and the idle turns I spent there

    /** the nearest enemy tower we know of, however far; none: across from the tower I was born at, so each goes its own way. At its edge with nothing to splash for 5 turns, or no step nearer for long: the
     *  next one */
    static MapLocation toFront() {
        MapLocation h = G.here;
        int r = G.round, s = ft == null ? -1 : Mem.slotAt(ft);
        if (ft != null) {
            int d = G.cheb(h, ft);
            if (s >= 0 && Mem.owner[s] != 2) ft = null;
            else {
                if (d < ftBest) { ftBest = d; ftR = r; }
                if (Aim.goal == null && d <= 6) ftNear++;
                if (ftNear > 5 || d > 6 && r - ftR > Plan.REACH_STALL + d / 2) { Jobs.giveUp(ft); ft = null; }
                else return ft;
            }
        }
        MapLocation best = null;
        int bd = 1 << 30;
        int[] fu = Jobs.farUntil;
        for (s = Mem.nRuin; --s >= 0; ) {
            if (Mem.owner[s] != 2 || fu[s] > r) continue;
            MapLocation l = Mem.ruin[s];
            int d = G.cheb(h, l);
            if (d < bd && !Jobs.isNoWay(l)) { bd = d; best = l; }
        }
        if (best == null && G.home != null) {
            best = Mem.mirror(G.home);
            if (Jobs.isNoWay(best) || (s = Mem.slotAt(best)) >= 0 && fu[s] > r) return null;
        }
        if (best == null) return null;
        ft = best;
        ftBest = G.cheb(h, best);
        ftR = r;
        ftNear = 0;
        return best;
    }

    static MapLocation front() {
        if (Mem.knownEnemy != null) return Mem.knownEnemy;
        if (G.home != null) return Mem.mirror(G.home);
        return Jobs.exploreTarget();
    }
}
