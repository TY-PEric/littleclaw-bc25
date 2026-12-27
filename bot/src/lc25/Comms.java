package lc25;

import battlecode.common.*;

/** Messages: [type 4][x 6][y 6][data 16]. Mechanics only: encoding, sending, receiving, relaying.
 *  What to report first comes from Plan.reportPri.
 *  RUIN: data = (round & 2047)<<5 | dirty<<4 | owner<<2 | towerType.  SYM: data = mask.
 *  Units report to an ally tower in range; when they reach a different tower they report everything again,
 *  so facts travel between towers that cannot hear each other. Towers pass facts to units in range and
 *  broadcast one fact a turn to other towers. */
public class Comms {
    static final int RUIN = 1, SYM = 2;

    static int ruinMsg(int s) {
        MapLocation l = Mem.ruin[s];
        return (RUIN << 28) | (l.x << 22) | (l.y << 16) | ((Mem.info[s] & 2047) << 5) | (Mem.dirty[s] << 4)
                | (Mem.owner[s] << 2) | Mem.ttype[s];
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
            // v1.12 towers: a ruin heard of is a known ruin tile, so the symmetry check can use it (units only compared
            // tiles they had seen themselves, and stayed at 2-3 possible symmetries all game)
            int i = y * G.W + x;
            if ((Mem.tile[i] & 7) == Mem.UNK && ((v >>> 5) & 2047) > 1) {
                int old = Mem.tile[i];
                Mem.tile[i] = (old & ~7) | Mem.RUIN;
                Mem.bbSet(x, y, old, Mem.tile[i]);
                Mem.newTile(Mem.ruin[s], Mem.RUIN);
            }
            int rnd = (v >>> 5) & 2047;
            if (rnd > Mem.info[s]) {
                int ow = (v >>> 2) & 3;
                Mem.setRuin(s, ow, v & 3, ow == 1 && Mem.tpaint[s] == 0 ? 150 : Mem.tpaint[s], rnd);
                Mem.setDirty(s, ow == 0 ? (v >>> 4) & 1 : 0, rnd);
                Mem.sentAt[s] = Mem.changed[s]; // heard it from a tower: no need to tell that tower back
            }
        } else if (t == SYM) {
            int m = Mem.sym & v & 7;
            if (m != 0) Mem.sym = m;
            Mem.symReported = Mem.sym;
        }
    }

    static MapLocation lastTower;

    /** a unit: report one fact to an ally tower in range (one message per turn) */
    static void unitReport() throws GameActionException {
        if (Clock.getBytecodesLeft() < 1200) return;
        RobotInfo[] rs = Mem.robots;
        MapLocation tw = null;
        for (int k = rs.length; --k >= 0; ) {
            RobotInfo r = rs[k];
            if (r.team == G.me && r.type.isTowerType() && G.here.distanceSquaredTo(r.location) <= 20) { tw = r.location; break; }
        }
        if (tw == null) return;
        if (!tw.equals(lastTower)) {
            // a different tower: it may not know anything we know
            for (int s = Mem.nRuin; --s >= 0; ) Mem.sentAt[s] = 0;
            Mem.symReported = 7;
            lastTower = tw;
        }
        int msg, slot = -1;
        if (Mem.sym != Mem.symReported) msg = symMsg();
        else {
            int best = -1, bestR = -1;
            for (int s = Mem.nRuin; --s >= 0; ) {
                if (Mem.changed[s] > Mem.sentAt[s]) {
                    int pr = Plan.reportPri(Mem.owner[s], Mem.dirty[s]);
                    if (pr > best || (pr == best && Mem.changed[s] > bestR)) { best = pr; bestR = Mem.changed[s]; slot = s; }
                }
            }
            if (slot < 0) return;
            msg = ruinMsg(slot);
        }
        if (G.rc.canSendMessage(tw, msg)) {
            G.rc.sendMessage(tw, msg);
            if (slot >= 0) Mem.sentAt[slot] = Mem.changed[slot];
            else Mem.symReported = Mem.sym;
        }
    }

    static int rot;
    static int newId = -1, newRound = -10;   // v1.12 towers: the unit this tower built last
    static int[] freeS = new int[Mem.MAXR];

    /** a tower: hand facts to units in range, one per unit, and broadcast one to other towers */
    static void towerRelay() throws GameActionException {
        int n = Mem.nRuin;
        if (n == 0) return;
        RobotInfo[] rs = Mem.robots;
        int sent = 0;
        // v1.12 towers: units learn free ruins first (half the messages; the rest rotate over everything as before)
        int nf = 0;
        for (int s = n; --s >= 0; ) if (Mem.owner[s] == 0 && Mem.info[s] > 0) freeS[nf++] = s;
        // v1.12 towers: a tower may send 20 messages a turn and gave each unit one, so our soldiers knew 2-8 of Mirage's
        // 22 ruins at r150 while the team had seen 87% of our half's by r100. Now up to 3 facts per unit a turn, 8 to
        // the unit this tower just built, and 3 broadcasts to towers in r2 80.
        for (int k = rs.length; --k >= 0 && sent < 16; ) {
            RobotInfo r = rs[k];
            if (r.team != G.me || r.type.isTowerType()) continue;
            if (G.here.distanceSquaredTo(r.location) > 20) continue;
            if (Clock.getBytecodesLeft() < 3000) break;
            if (!G.rc.canSendMessage(r.location)) continue;
            int per = (r.ID == newId && G.round - newRound <= 2) ? 8 : 3;
            for (int j = 0; j < per && sent < 16; j++) {
                int msg;
                if (j == 0 && ((G.round + r.ID) & 7) == 0) msg = symMsg();
                else {
                    int q = rot * 7 + r.ID + j;
                    int s = nf > 0 && (j & 1) == 0 ? freeS[q % nf] : q % n;
                    if (Mem.info[s] == 0) continue;
                    msg = ruinMsg(s);
                }
                G.rc.sendMessage(r.location, msg);
                sent++;
            }
        }
        rot++;
        for (int j = 0; j < 3 && G.rc.canBroadcastMessage() && Clock.getBytecodesLeft() > 1500; j++) {
            int s = (G.round * 3 + j) % (n + 1);
            int msg = s == n ? symMsg() : (Mem.info[s] > 0 ? ruinMsg(s) : 0);
            if (msg != 0) G.rc.broadcastMessage(msg);
        }
    }
}
