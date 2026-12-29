#!/usr/bin/env python3
"""mknavt25.py SRC DST [SALT] (run from the arena folder): a movement-test bot from bot package SRC.

DST is SRC with its own RobotPlayer: towers spawn their scenario quota of moppers (one a round), each unit senses like
the real bot (Mem.scan, Mem.senseUnits) and walks with the real Nav.goTo to the target tools/scen25.py gave it, then
stays. The WHY string reads nav|target|step / follow / stay / arrived, so a replay shows what the pathing did.
Needs SRC to have G (init, startTurn, endTurn, why, spawnRound, home), Mem.scan(int), Mem.senseUnits(), Nav.goTo."""
import os, re, sys, glob, shutil, subprocess
HERE = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
sys.path.insert(0, os.path.join(HERE, 'tools'))
import scen25

src, dst = sys.argv[1], sys.argv[2]
SALT = int(sys.argv[3]) if len(sys.argv) > 3 else 0   # salted runs of one map: another random seed, and each unit
                                                     # waits 0-3 turns after it spawns (other meeting times)
S, D = os.path.join(HERE, 'src', src), os.path.join(HERE, 'src', dst)
if os.path.exists(D):
    shutil.rmtree(D)
shutil.copytree(S, D)
for fn in glob.glob(os.path.join(D, '*.java')):
    s = open(fn).read()
    s = re.sub(r'\bpackage %s;' % src, 'package %s;' % dst, s)
    if SALT and fn.endswith('G.java'):
        s = s.replace('seed = id * 48271 + 11;', 'seed = id * 48271 + 11 + %d;' % (SALT * 7919))
    open(fn, 'w').write(s)
DBG = ' + " " + Nav.dbg()' if 'static String dbg()' in open(os.path.join(S, 'Nav.java')).read() else ''
rp = '''package %s;

import battlecode.common.*;

/** movement test (tools/mknavt25.py): see tools/scen25.py */
public class RobotPlayer {
    static MapLocation tgt;
    static int spawned;
    static int DELAY;   // turns a unit waits after it spawns (salted runs: other meeting times, other jams)

    public static void run(RobotController rc) throws GameActionException {
        G.init(rc);
        DELAY = %s;
        while (true) {
            try {
                G.startTurn();
                if (rc.getType().isTowerType()) tower(rc);
                else unit(rc);
            } catch (GameActionException e) {
                G.exceptions++;
                G.lastErr = "GA:" + e.getType();
            } catch (Exception e) {
                G.exceptions++;
                G.lastErr = "EX:" + e.getMessage();
            }
            G.endTurn();
            Clock.yield();
        }
    }

    static void tower(RobotController rc) throws GameActionException {
        if (G.round >= Scen.rounds()) rc.resign();
        if (spawned >= Scen.quota(rc.getLocation()) || !rc.isActionReady()) return;
        MapLocation h = rc.getLocation();
        for (Direction d : Direction.allDirections()) {
            if (d == Direction.CENTER) continue;
            MapLocation l = h.add(d);
            if (rc.canBuildRobot(UnitType.MOPPER, l)) {
                rc.buildRobot(UnitType.MOPPER, l);
                spawned++;
                return;
            }
        }
    }

    static void unit(RobotController rc) throws GameActionException {
        boolean full;
        if (G.round == G.spawnRound) full = G.W * G.H <= 1600;
        else if (G.round == G.spawnRound + 1) full = true;
        else full = ((G.round + G.id) & 1) == 0;
        Mem.scan(full ? -1 : 8);
        Mem.senseUnits();
        if (G.home == null) {
            int bd = 1 << 30;
            for (RobotInfo r : Mem.robots) {
                if (r.team == G.me && r.type.isTowerType()) {
                    int d = G.here.distanceSquaredTo(r.location);
                    if (d < bd) { bd = d; G.home = r.location; }
                }
            }
            if (G.home == null) G.home = G.here;
        }
        if (tgt == null) tgt = Scen.target(G.home, G.spawnRound);
        if (tgt == null) { G.why("nav", G.here, "no target"); return; }
        if (G.here.equals(tgt)) { G.why("nav", tgt, "arrived"); return; }
        if (G.round < G.spawnRound + DELAY) { G.why("nav", tgt, "delay"); return; }
        boolean moved = Nav.goTo(tgt);
        G.here = rc.getLocation();
        G.why("nav", tgt, (G.here.equals(tgt) ? "arrived" : moved ? (Nav.following ? "follow" : "step") : "stay")%s);
    }
}
''' % (dst, ('(int) (((rc.getID() * 48271L + %d) >>> 6) %% 4)' % (SALT * 7919)) if SALT else '0', DBG)
open(os.path.join(D, 'RobotPlayer.java'), 'w').write(rp)
scen25.write_java(dst)
r = subprocess.run([sys.executable, os.path.join(HERE, 'arena.py'), 'build', dst], capture_output=True, text=True)
print((r.stdout + r.stderr).strip().splitlines()[-1])
