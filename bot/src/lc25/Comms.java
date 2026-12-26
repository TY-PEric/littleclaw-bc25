package lc25;

import battlecode.common.*;

/** Messages: [type 4][x 6][y 6][data 16]. Units report to a tower they touch by paint; towers pass facts on to
 *  units in range and broadcast them to other towers. RUIN: data = round<<4 | owner<<2 | towerType. SYM: data = mask. */
public class Comms {
    static final int RUIN = 1, SYM = 2;

    static int ruinMsg(int s) {
        MapLocation l = Mem.ruin[s];
        return (RUIN << 28) | (l.x << 22) | (l.y << 16) | ((Mem.info[s] & 4095) << 4) | (Mem.owner[s] << 2) | Mem.ttype[s];
    }

    static int symMsg() {
        return (SYM << 28) | Mem.sym;
    }

    static void read() throws GameActionException {
        Message[] ms = G.rc.readMessages(-1);
        for (int k = ms.length; --k >= 0; ) apply(ms[k].getBytes());
    }

    static void apply(int v) {
        int t = (v >>> 28) & 15;
        if (t == RUIN) {
            int x = (v >>> 22) & 63, y = (v >>> 16) & 63;
            if (x >= G.W || y >= G.H) return;
            int s = Mem.slotOf(new MapLocation(x, y));
            if (s < 0) return;
            int rnd = (v >>> 4) & 4095;
            if (rnd > Mem.info[s]) {
                int ow = (v >>> 2) & 3;
                Mem.setRuin(s, ow, v & 3, ow == 1 && Mem.tpaint[s] == 0 ? 150 : Mem.tpaint[s], rnd);
                Mem.sentAt[s] = rnd; // heard it, no need to report it back
            }
        } else if (t == SYM) {
            int m = Mem.sym & v & 7;
            if (m != 0) Mem.sym = m;
            Mem.symReported = Mem.sym;
        }
    }

    /** a unit: report one new fact to an ally tower in range (one message per turn) */
    static void unitSend() throws GameActionException {
        RobotInfo[] rs = Mem.robots;
        MapLocation tw = null;
        for (int k = rs.length; --k >= 0; ) {
            RobotInfo r = rs[k];
            if (r.team == G.me && r.type.isTowerType() && G.here.distanceSquaredTo(r.location) <= 20) { tw = r.location; break; }
        }
        if (tw == null) return;
        int msg = 0, slot = -1;
        if (Mem.sym != Mem.symReported) msg = symMsg();
        else {
            int best = -1;
            for (int s = Mem.nRuin; --s >= 0; ) {
                if (Mem.info[s] > Mem.sentAt[s]) {
                    int pr = Mem.owner[s] == 2 ? 3 : (Mem.owner[s] == 0 ? 2 : 1);
                    if (pr > best) { best = pr; slot = s; }
                }
            }
            if (slot < 0) return;
            msg = ruinMsg(slot);
        }
        if (G.rc.canSendMessage(tw, msg)) {
            G.rc.sendMessage(tw, msg);
            if (slot >= 0) Mem.sentAt[slot] = Mem.info[slot];
            else Mem.symReported = Mem.sym;
        }
    }

    static int rot;

    /** a tower: hand facts to units in range, one per unit, and broadcast one to other towers */
    static void towerSend() throws GameActionException {
        int n = Mem.nRuin;
        if (n == 0) return;
        RobotInfo[] rs = Mem.robots;
        int sent = 0;
        for (int k = rs.length; --k >= 0 && sent < 18; ) {
            RobotInfo r = rs[k];
            if (r.team != G.me || r.type.isTowerType()) continue;
            if (G.here.distanceSquaredTo(r.location) > 20) continue;
            int msg;
            if (((G.round + r.ID) & 7) == 0) msg = symMsg();
            else {
                int s = (rot + r.ID) % n;
                if (Mem.info[s] == 0) continue;
                msg = ruinMsg(s);
            }
            if (G.rc.canSendMessage(r.location, msg)) { G.rc.sendMessage(r.location, msg); sent++; }
        }
        rot++;
        if (G.rc.canBroadcastMessage()) {
            int s = G.round % (n + 1);
            int msg = s == n ? symMsg() : (Mem.info[s] > 0 ? ruinMsg(s) : 0);
            if (msg != 0) G.rc.broadcastMessage(msg);
        }
    }
}
