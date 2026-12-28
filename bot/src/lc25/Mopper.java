package lc25;

import battlecode.common.*;

/** Mopper execution: act (Micro.mop) before and after moving toward the job's target. */
public class Mopper {
    static void turn() throws GameActionException {
        Unit.start("MOP");
        Jobs.pick();
        G.prof();
        // lc25eh health: as soldiers, a first turn short of bytecodes ends here (the rest ran a round late on old sensing)
        if (G.round == G.spawnRound && Clock.getBytecodesLeft() < 4000) { G.why("wait", null, "spawn turn short of bytecodes"); return; }
        if (Jobs.job != Plan.REFILL && Mem.nEnemyUnits == 0 && G.rc.getPaint() < 70) Unit.topUp(true);   // lc25
        MapLocation t = Jobs.tgt;
        MapLocation focus = Jobs.job == Plan.CLEAN ? t : null;
        boolean acted = Micro.mop(focus);
        switch (Jobs.job) {
            case Plan.REFILL:
                if (!Unit.refill(t)) Jobs.set(Plan.EXPLORE, null, "tower gone");
                break;
            case Plan.CLEAN: cleanRuin(t); break;
            case Plan.HUNT:
            case Plan.MOP:
                if (G.here.distanceSquaredTo(t) > 1) Nav.goTo(t);
                break;
            default:
                Nav.goTo(t);
                break;
        }
        if (!acted) Micro.mop(focus);
        // lc25ca: cooling down next to the enemy paint: stand where fewer allies touch me (moppers lose paint twice as
        // fast off our paint, and cleaning a ruin's 5x5 put them next to the soldiers painting it: 9% of our paint
        // lost to crowding against the champion)
        MapLocation w = Jobs.job == Plan.CLEAN ? work : (Jobs.job == Plan.MOP ? t : null);
        if (w != null && G.here.distanceSquaredTo(w) <= 2) Unit.settle(w, 2);
        // lc25du: next to a tower with paint to spare, fill up with the action left (the champion's moppers draw 19 times
        // a game, 90% at paint towers; ours 13, 12.7 a game starve within 4 tiles of a tower holding 54 on average)
        if (Jobs.job != Plan.REFILL && Clock.getBytecodesLeft() > 1500) Unit.topUp(false);   // lc25
        Unit.standOff();   // lc25dq health check 3
        G.prof();
        Comms.unitReport();
    }

    /** go to the enemy paint inside the ruin's 5x5; when none is left, clear the ruin's flag */
    static MapLocation work;   // lc25ca: the enemy tile of the ruin's 5x5 I go for (null: none known)

    static void cleanRuin(MapLocation ru) throws GameActionException {
        work = null;
        int w = G.W;
        char[] t = Mem.tile;
        MapLocation h = G.here, best = null;
        int bd = 1 << 30, unknown = 0;
        for (int dx = -2; dx <= 2; dx++) {
            int x = ru.x + dx;
            if (x < 0 || x >= w) continue;
            for (int dy = -2; dy <= 2; dy++) {
                int y = ru.y + dy;
                if (y < 0 || y >= G.H) continue;
                int c = t[y * w + x] & 7;
                if (c == Mem.UNK) { unknown++; continue; }
                if (c != Mem.ENEMY) continue;
                int d = (x - h.x) * (x - h.x) + (y - h.y) * (y - h.y);
                if (d < bd) { bd = d; best = new MapLocation(x, y); }
            }
        }
        if (best == null && unknown == 0) {
            Mem.setDirty(Mem.slotAt(ru), 0, G.round);
            Jobs.set(Plan.EXPLORE, null, "ruin cleaned");
            return;
        }
        MapLocation go = best != null ? best : ru;
        work = best;
        if (h.distanceSquaredTo(go) > 2) Nav.goTo(go);
        G.why("clean", ru, best != null ? "enemy paint on ruin" : "going to look");
    }
}
