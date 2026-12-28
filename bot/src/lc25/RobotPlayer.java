package lc25;

import battlecode.common.*;

/** Little Claw 2025 rehearsal bot, first version ("dumb but complete").
 *  Layers: Mem (world model) -> Nav, Comms (tools) -> Plan (knobs, STYLE) + Jobs (one dispatcher) -> Micro;
 *  Soldier, Mopper, Splasher, Tower only execute. See bots/lc25/设计.md. */
public class RobotPlayer {
    public static void run(RobotController rc) throws GameActionException {
        if (rc.getRoundNum() > Plan.STEP_FROM) Unit.firstStep(rc);
        G.init(rc);
        while (true) {
            try {
                G.startTurn();
                switch (rc.getType()) {
                    case SOLDIER: Soldier.turn(); break;
                    case SPLASHER: Splasher.turn(); break;
                    case MOPPER: Mopper.turn(); break;
                    default: Tower.turn(); break;
                }
            } catch (GameActionException e) {
                G.exceptions++;
                G.lastErr = "GA:" + e.getType();
                if (G.DEV) e.printStackTrace();
            } catch (Exception e) {
                G.exceptions++;
                G.lastErr = "EX:" + e.getMessage();
                if (G.DEV) e.printStackTrace();
            }
            G.endTurn();
            Clock.yield();
        }
    }
}
