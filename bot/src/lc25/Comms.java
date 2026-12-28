package lc25;

import battlecode.common.*;

/** Messages: [type 4][x 6][y 6][data 16]. Mechanics only: encoding, sending, receiving, relaying.
 *  What to report first comes from Plan.reportPri.
 *  RUIN: data = (round & 2047)<<5 | dirty<<4 | owner<<2 | towerType.  SYM: data = mask.
 *  CLAIM (lc25el): data = round<<5 | steps/2 (31: given up): a soldier of ours goes to build on this free ruin.
 *  Units report to an ally tower in range; when they reach a different tower they report everything again,
 *  so facts travel between towers that cannot hear each other. Towers pass facts to units in range and
 *  broadcast one fact a turn to other towers. */
public class Comms {
    static final int RUIN = 1, SYM = 2, CELLS = 3, CLAIM = 4, SECTOR = 5;   // v1.13 expansion: CELLS = [type 4][word 4][24 cell bits]

    static int claimMsg(int s) {
        MapLocation l = Mem.ruin[s];
        return (CLAIM << 28) | (l.x << 22) | (l.y << 16) | ((Mem.clAt[s] & 2047) << 5) | Mem.clSt[s];
    }

    /** what to tell a unit about free ruin s: that somebody has it, or the plain fact */
    static int freeMsg(int s) {
        return Mem.clEnd[s] > G.round && Mem.dirty[s] == 0 ? claimMsg(s) : ruinMsg(s);
    }

    // a soldier: the slot it has claimed, when it last told a tower so, the rounds of its own last claims (they come back
    // from towers), the slot to give up at the next tower, and the slot a tower said another soldier has (Jobs.ended)
    static int myS = -1, told = -100, dropS = -1, lost = -1, nMine;
    static int[] mine = new int[6];
    static MapLocation toldTower;
    // a tower: claims to answer (another soldier has the ruin, or a tower stands there)
    static int[] rpId = new int[8], rpS = new int[8];
    static int nRp;

    static void claimIn(int v, int from) {
        int x = (v >>> 22) & 63, y = (v >>> 16) & 63, at = (v >>> 5) & 2047, st = v & 31;
        if (x >= G.W || y >= G.H) return;
        int s = Mem.slotOf(new MapLocation(x, y));
        if (s < 0) return;
        int i = y * G.W + x;
        if ((Mem.tile[i] & 7) == Mem.UNK) {
            int old = Mem.tile[i];
            Mem.tile[i] = (char) ((old & ~7) | Mem.RUIN);
            Mem.bbSet(x, y, old, Mem.tile[i]);
            Mem.newTile(x, y, Mem.RUIN);
        }
        if (Mem.info[s] == 0) Mem.setRuin(s, 0, 0, 0, 1);
        if (G.type.isTowerType()) {
            int by = 0;
            for (int k = Mem.robots.length; --k >= 0; ) if (Mem.robots[k].ID == from) { if (!Mem.robots[k].type.isTowerType()) by = from; break; }
            if (by != 0 && st != 31 && (Mem.owner[s] != 0 || (Mem.clEnd[s] > G.round && Mem.clBy[s] != by
                    && Mem.clArr[s] <= Mem.arrival(at, st) - 2))) {
                for (int k = nRp; --k >= 0; ) if (rpId[k] == by) return;
                if (nRp < 8) { rpId[nRp] = by; rpS[nRp++] = s; }
                return;
            }
            if (at <= Mem.clAt[s]) return;
            Mem.setClaim(s, at, st);
            Mem.clBy[s] = by;
            return;
        }
        if (s == myS) {
            for (int k = mine.length; --k >= 0; ) if (mine[k] == at) return;   // my own, back from a tower
            if (st == 31 || Mem.arrival(at, st) > Mem.clArr[s] - 2 || Mem.arrival(at, st) + Plan.CLAIM_WORK <= G.round
                    || G.here.distanceSquaredTo(Mem.ruin[s]) <= 8) return;
            lost = s;
            myS = -1;
            Mem.setClaim(s, at, st);
            return;
        }
        if (at > Mem.clAt[s]) Mem.setClaim(s, at, st);
    }

    /** a soldier, end of its turn: keep the claim in step with the job; the message to send now, or 0 */
    static int claimOut(MapLocation tw) {
        int s = Jobs.claimSlot();
        if (s != myS) {
            if (myS >= 0) {
                if (Mem.owner[myS] == 0 && told > 0) dropS = myS;
                if (Mem.owner[myS] == 0) Mem.clEnd[myS] = 0;
            }
            myS = s;
            told = -100;
            if (s >= 0) {
                Mem.setClaim(s, G.round, Math.min(30, (G.cheb(G.here, Mem.ruin[s]) + 1) >> 1));
                if (dropS == s) dropS = -1;
                if (lost == s) lost = -1;
            }
        }
        if (tw == null) return 0;
        if (myS >= 0 && (G.round - told >= 15 || !tw.equals(toldTower))) {
            told = G.round;
            toldTower = tw;
            Mem.setClaim(myS, G.round, Math.min(30, (G.cheb(G.here, Mem.ruin[myS]) + 1) >> 1));
            mine[nMine++ % mine.length] = G.round;
            return claimMsg(myS);
        }
        if (dropS >= 0) {
            s = dropS;
            dropS = -1;
            if (Mem.owner[s] != 0) return 0;
            MapLocation l = Mem.ruin[s];
            return (CLAIM << 28) | (l.x << 22) | (l.y << 16) | (G.round << 5) | 31;
        }
        return 0;
    }

    static int cellMsg(int w) {
        return (CELLS << 28) | (w << 24) | Mem.cellSeen[w];
    }

    static int ruinMsg(int s) {
        MapLocation l = Mem.ruin[s];
        int b4 = Mem.owner[s] == 1 ? (Mem.tpaint[s] >= 120 ? 1 : 0) : Mem.dirty[s];   // ne05
        return (RUIN << 28) | (l.x << 22) | (l.y << 16) | ((Mem.info[s] & 2047) << 5) | (b4 << 4)
                | (Mem.owner[s] << 2) | Mem.ttype[s];
    }

    static int symCast;
    static int symMsg() {
        return (SYM << 28) | Mem.sym | (Mem.base == null ? 0 : Mem.base.x << 22 | Mem.base.y << 16 | 8);   // in1: and where we started
    }

    static void read() throws GameActionException {
        // lc25el: a message stays readable for 5 rounds and was applied again every turn; only those since my last turn
        Message[] ms = G.rc.readMessages(-1);
        nRp = 0;
        // in1: from the oldest unread on; what does not fit into this turn waits for the next (they stay 5 rounds). ne05 stopped at 10500 bytecodes left and dropped the rest: a new unit read none of
        // what its tower tells it in its first two turns (symmetry, enemy towers, free ruins), the others two or three messages a turn
        int minBc = G.type.isTowerType() ? 6000 : G.round == G.spawnRound ? G.type == UnitType.SOLDIER ? 6500 : 4500 : 7000;
        int k = ms.length, n = k, skip = seenN;
        while (k > 0 && ms[k - 1].getRound() >= seenR) k--;
        for (; k < n; k++) {
            Message m = ms[k];
            int at = m.getRound();
            if (at == seenR && skip > 0) { skip--; continue; }
            if (Clock.getBytecodesLeft() < minBc) return;
            if (at == seenR) seenN++;
            else { seenR = at; seenN = 1; skip = 0; }
            int v = m.getBytes();
            if ((v >>> 28) == CLAIM) claimIn(v, m.getSenderID());
            else if ((v >>> 28) == SECTOR) Scout.hear(v, m.getRound());
            else apply(v);
        }
    }
    static int seenR = -1, seenN;   // in1: every message of the rounds before seenR is read, and the first seenN of round seenR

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
                Mem.tile[i] = (char) ((old & ~7) | Mem.RUIN);
                Mem.bbSet(x, y, old, Mem.tile[i]);
                Mem.newTile(x, y, Mem.RUIN);
            }
            int rnd = (v >>> 5) & 2047;
            if (rnd > Mem.info[s]) {
                int ow = (v >>> 2) & 3, tt = v & 3, b4 = (v >>> 4) & 1;   // ne01
                int p = Mem.tpaint[s];
                if (ow == 1 && rnd > Mem.tpAt[s]) {
                    p = b4 != 0 ? (p >= 120 ? p : 300) : (tt == 0 ? 50 : 0);   // ne05
                    Mem.tpAt[s] = rnd;
                }
                Mem.setRuin(s, ow, tt, p, rnd);
                Mem.setDirty(s, ow == 0 ? b4 : 0, rnd);
                Mem.sentAt[s] = Mem.changed[s]; // heard it from a tower: no need to tell that tower back
            }
        } else if (t == CELLS) {
            int w = (v >>> 24) & 15;
            if (w < Mem.NW) {
                int b = v & 0xFFFFFF;
                if ((b & ~Mem.cellSeen[w]) != 0) Mem.cellAt[w] = G.round;
                Mem.cellSeen[w] |= b;
                Mem.cellSent[w] |= b;
            }
        } else if (t == SYM) {
            if ((v & 8) != 0 && Mem.base == null) Mem.base = new MapLocation((v >>> 22) & 63, (v >>> 16) & 63);   // in1
            int m = Mem.sym & v & 7;
            if (m != 0) Mem.sym = m;
            Mem.symReported = Mem.sym;
        }
    }

    static MapLocation lastTower;

    /** a unit: report one fact to an ally tower in range (one message per turn) */
    // lc25el: on big maps at round 100 the team had seen 48 of the 144 cells and the average tower knew of 14: with two
    // towers in reach only the first in the list was tried, connected by paint or not; every other tower counted as one
    // that knows nothing; and the seen cells went out word by word from the first, not the one with the most news
    static void unitReport() throws GameActionException {
        int bc = Clock.getBytecodesLeft();
        if (bc < 2500) return;   // ne05
        RobotInfo[] rs = Mem.robots;
        MapLocation tw = null;
        for (int k = rs.length; --k >= 0; ) {
            RobotInfo r = rs[k];
            if (r.team == G.me && r.type.isTowerType() && G.here.distanceSquaredTo(r.location) <= 20
                    && G.rc.canSenseRobotAtLocation(r.location) && G.rc.canSendMessage(r.location)) { tw = r.location; break; }
        }
        int cl = G.type == UnitType.SOLDIER && bc >= 2800 ? claimOut(tw) : 0;   // ne05
        if (tw == null) return;
        if (cl == 0 && G.BIG) {   // lc25el: the sector I go to look at
            cl = Scout.claimOut();
            if (cl != 0) Scout.tell = false;
        }
        if (cl != 0) {   // ne01
            if (Clock.getBytecodesLeft() >= 250 && G.rc.canSenseRobotAtLocation(tw) && G.rc.canSendMessage(tw, cl)) G.rc.sendMessage(tw, cl);   // ne05
            return;
        }
        if (!tw.equals(lastTower)) {
            // a tower the last one cannot reach may not know anything we know (towers pass news on within r2 80)
            int ls = lastTower == null ? -1 : Mem.slotAt(lastTower);   // ne01
            if (lastTower == null || lastTower.distanceSquaredTo(tw) > 80 || ls < 0 || Mem.owner[ls] != 1) {
                for (int s = Mem.nRuin; --s >= 0; ) Mem.sentAt[s] = 0;
                for (int w = Mem.NW; --w >= 0; ) Mem.cellSent[w] = 0;
                Mem.symReported = 7;
                newTower = G.round;
            }
            lastTower = tw;
        }
        int msg, slot = -1, cw = -1;
        // v1.13 expansion: every other turn the seen cells go first (headphones, round 100: 20-30 ruin facts went ahead)
        bc = Clock.getBytecodesLeft();   // ne05
        if (G.BIG && Mem.sym == Mem.symReported && ((G.round & 1) == 0 || bc < 3000)) cw = cellNews();
        if (cw < 0 && bc < 3000) return;
        if (cw >= 0) msg = cellMsg(cw);
        else if (Mem.sym != Mem.symReported) msg = symMsg();
        else {
            int best = -1, bestR = -1;
            for (int s = Mem.nRuin; --s >= 0; ) {
                if (Mem.changed[s] > Mem.sentAt[s]) {
                    int pr = Plan.reportPri(Mem.owner[s], Mem.dirty[s]);
                    if (G.round - Mem.changed[s] <= Plan.NEWS) pr = 4;   // lc25el: news first, newest first
                    if (pr > best || (pr == best && Mem.changed[s] > bestR)) { best = pr; bestR = Mem.changed[s]; slot = s; }
                }
            }
            if (slot >= 0) msg = ruinMsg(slot);
            else {
                if (G.BIG) cw = cellNews();
                if (cw < 0) return;
                msg = cellMsg(cw);
            }
        }
        // the engine throws a NullPointerException (not a GameActionException) when no robot stands at tw, which
        // happens when an over-limit turn resumes a round later and the tower fell meanwhile
        if (Clock.getBytecodesLeft() < 250 || !G.rc.canSenseRobotAtLocation(tw)) return;   // ne05
        if (G.rc.canSendMessage(tw, msg)) {
            G.rc.sendMessage(tw, msg);
            if (slot >= 0) Mem.sentAt[slot] = Mem.changed[slot];
            else if (cw >= 0) { Mem.cellSent[cw] = Mem.cellSeen[cw]; Mem.cellMine[cw] = 0; }
            else Mem.symReported = Mem.sym;
        }
    }

    static int newTower = -100;   // the round I met a tower that may know nothing of what I know

    /** the word of seen cells with the most the tower does not know (its own words reach me the turn after I arrive: until
     *  then, the most that no tower has heard from me), or -1 */
    static int cellNews() {
        int best = 0, bw = -1;
        boolean blind = G.round == newTower;
        for (int w = Mem.NW; --w >= 0; ) {
            int n = Integer.bitCount(blind ? Mem.cellMine[w] : Mem.cellSeen[w] & ~Mem.cellSent[w]);
            if (n > best) { best = n; bw = w; }
        }
        return bw;
    }

    static int rot, serveAt;
    static int newId = -1, newRound = -10;   // v1.12 towers: the unit this tower built last
    static int[] freeS = new int[Mem.MAXR];
    static int[] newsS = new int[12], nearS = new int[8];   // lc25el: facts changed lately; the nearest free ruins
    static int nNews, nNear;
    static int[] inReach = new int[24], wasReach = new int[24];   // lc25el: units in reach last turn
    static int nReach;

    /** lc25el: a tower's next piece of news not yet broadcast by it (the newest change of a ruin, or claim), or 0: each
     *  tower repeats a change once, so it runs through the towers in reach (r2 80) in a round a hop. Before, 3 facts a turn
     *  in rotation over all: a new tower was news to its neighbour after 6 rounds on average, 12 a hop */
    static int castNews() {
        int best = 0, bs = -1;
        boolean cl = false;
        for (int s = Mem.nRuin; --s >= 0; ) {
            int c = Mem.changed[s];
            if (c > Mem.factCast[s] && c > best && Mem.info[s] > 1) { best = c; bs = s; cl = false; }
            c = Mem.clAt[s];
            if (c > Mem.clCast[s] && c > best) { best = c; bs = s; cl = true; }
        }
        if (bs < 0) return 0;
        if (cl) { Mem.clCast[bs] = Mem.clAt[bs]; return claimMsg(bs); }
        Mem.factCast[bs] = Mem.changed[bs];
        return ruinMsg(bs);
    }

    /** lc25el: a sector claim or seen cells not yet broadcast by this tower, or 0 */
    static int mapNews() {
        int g = Scout.news;
        if (g != 0) {
            Scout.news = g & (g - 1);
            return Scout.msg((g & 1) != 0 ? 0 : (g & 2) != 0 ? 1 : (g & 4) != 0 ? 2 : 3);
        }
        for (int w = Mem.NW; --w >= 0; ) if ((Mem.cellSeen[w] & ~Mem.cellCast[w]) != 0) {
            Mem.cellCast[w] = Mem.cellSeen[w];
            return cellMsg(w);
        }
        return 0;
    }

    // in1: the ruins round this tower, nearest first. Units heard about ruins picked at random from all (90 on DefaultHuge): after round 300 half of our splashers' attack turns went to towers that were ours
    static final int ROUND_N = 14, ROUND_R = 16;
    static final int[] roundS = new int[ROUND_N], roundD = new int[ROUND_N];
    static int nRound, roundOf;

    static void roundRuins() {
        nRound = 0;
        roundOf = Mem.nRuin;
        for (int s = roundOf; --s >= 0; ) {
            int c = G.cheb(G.here, Mem.ruin[s]), i;
            if (c == 0 || c > ROUND_R || nRound == ROUND_N && c >= roundD[ROUND_N - 1]) continue;
            for (i = nRound < ROUND_N ? nRound++ : ROUND_N - 1; i > 0 && roundD[i - 1] > c; i--) { roundD[i] = roundD[i - 1]; roundS[i] = roundS[i - 1]; }
            roundD[i] = c;
            roundS[i] = s;
        }
    }

    /** a tower: hand facts to units in range, one per unit, and broadcast one to other towers */
    static void towerRelay() throws GameActionException {
        int n = Mem.nRuin;
        if (n == 0) return;
        RobotInfo[] rs = Mem.robots;
        int sent = 0;
        if (roundOf != n) roundRuins();   // in1
        // v1.12 towers: units learn free ruins first (half the messages; the rest rotate over everything as before)
        int nf = 0;
        nNews = 0;
        for (int s = n; --s >= 0; ) {
            if (Mem.owner[s] == 0 && Mem.info[s] > 0) freeS[nf++] = s;
            if (G.round - Mem.changed[s] <= Plan.NEWS / 2 && Mem.info[s] > 1 && nNews < 12) newsS[nNews++] = s;
        }
        nNear = 0;
        if (G.round - newRound <= 2) {   // a unit built this turn or the last two: its nearest free ruins
            int from = -1;
            int e0 = 1 << 30, e1 = e0, e2 = e0;   // fm1: the three nearest enemy towers
            if (G.round == newRound && G.round >= Plan.GUESS_FROM) for (int s = n; --s >= 0; ) {
                if (Mem.owner[s] != 2) continue;
                int key = G.cheb(G.here, Mem.ruin[s]) * 128 + s;
                if (key < e0) { e2 = e1; e1 = e0; e0 = key; }
                else if (key < e1) { e2 = e1; e1 = key; }
                else if (key < e2) e2 = key;
            }
            if (e0 != 1 << 30) nearS[nNear++] = e0 & 127;
            if (e1 != 1 << 30) nearS[nNear++] = e1 & 127;
            if (e2 != 1 << 30) nearS[nNear++] = e2 & 127;
            int cap = nNear + 5;
            while (nNear < cap) {
                int best = 1 << 30, bs = -1;
                for (int k = nf; --k >= 0; ) {
                    int s = freeS[k], key = G.cheb(G.here, Mem.ruin[s]) * 128 + s;
                    if (key > from && key < best) { best = key; bs = s; }
                }
                if (bs < 0) break;
                from = best;
                nearS[nNear++] = bs;
            }
        }
        // v1.12 towers: a tower may send 20 messages a turn and gave each unit one, so our soldiers knew 2-8 of Mirage's
        // 22 ruins at r150 while the team had seen 87% of our half's by r100. Now up to 3 facts per unit a turn, 8 to
        // the unit this tower just built, and 3 broadcasts to towers in r2 80.
        // lc25el: the map words: seen cells, then who sweeps which sector; all of them to a new unit on its second turn, two a
        // turn (on top of its facts) to the soldiers and moppers in reach
        int nMap = G.BIG ? Mem.NW + ((Scout.NS + 3) >> 2) : 0, nIn = 0;
        int[] was = inReach, now = wasReach;   // the units in reach last turn / this turn
        int nWas = nReach;
        int fi = -1, q0 = rs.length;
        if (G.round - newRound <= 2) for (int k = q0; --k >= 0; ) if (rs[k].ID == newId) { fi = k; break; }   // in1
        for (; q0 >= 0 && sent < 16; q0--) {
            int at = q0 == rs.length ? fi : (q0 + serveAt) % rs.length;
            if (at < 0 || at == fi && q0 < rs.length) continue;
            RobotInfo r = rs[at];
            if (r.team != G.me || r.type.isTowerType()) continue;
            if (G.here.distanceSquaredTo(r.location) > 20) continue;
            if (Clock.getBytecodesLeft() < 3500) break;   // ne05
            if (!G.rc.canSenseRobotAtLocation(r.location) || !G.rc.canSendMessage(r.location)) continue;
            boolean fresh = r.ID == newId && G.round - newRound <= 2, came = nMap > 0 && r.type != UnitType.SPLASHER;
            if (came) for (int q = nWas; --q >= 0; ) if (was[q] == r.ID) { came = false; break; }
            if (nIn < 24) now[nIn++] = r.ID;
            for (int q = nRp; --q >= 0; ) if (rpId[q] == r.ID) {   // lc25el: "somebody has it" / "a tower stands there"
                int s = rpS[q];
                if (G.rc.canSendMessage(r.location)) {   // ne01
                    G.rc.sendMessage(r.location, Mem.owner[s] != 0 ? ruinMsg(s) : claimMsg(s));
                    sent++;
                }
                break;
            }
            // v1.13 expansion: the seen-cell words, all of them to a new unit on its first turn (on top of its 8 facts),
            // one every other turn to the others (in place of their third fact)
            int words = fresh ? (G.round - newRound == 1 ? nMap : 0) : (came ? nMap : 0);
            int per = (fresh ? 8 : 3) + words;
            if (words == 0 && nMap > 0 && !fresh && r.type != UnitType.SPLASHER) {
                for (int w = Mem.NW; --w >= 0 && sent < 16 && Clock.getBytecodesLeft() > 2500; ) if (Mem.cellAt[w] >= G.round - 1) {   // ne05
                    if (!G.rc.canSendMessage(r.location)) break;
                    G.rc.sendMessage(r.location, cellMsg(w));
                    sent++;
                }
            }
            boolean told1 = false;
            for (int j = 0; j < per && sent < 16 && Clock.getBytecodesLeft() > 2500; j++) {   // ne05
                int msg;
                if (j < words) {
                    msg = j >= Mem.NW ? Scout.msgIf(j - Mem.NW) : (Mem.cellSeen[j] == 0 ? 0 : cellMsg(j));
                    if (msg == 0) continue;
                } else if (j == words && !told1 && (((G.round + r.ID) & 7) == 0 || fresh && G.round == newRound && (Mem.sym & Mem.sym - 1) == 0)) {   // fm1
                    msg = symMsg();
                    if (fresh) { told1 = true; per++; words++; }
                }
                else {
                    // lc25el: a new unit hears the nearest free ruins first; the others, every other fact, what changed lately
                    int q = rot * 7 + r.ID + j, s;
                    if (fresh && j - words < nNear) s = nearS[j - words];
                    else if (!fresh && nRound > 0 && (r.type == UnitType.SPLASHER ? (j & 1) == 0 : (j & 1) != 0 && (rot + r.ID & 1) == 0)) s = roundS[(r.type == UnitType.SPLASHER ? rot * 2 + r.ID + (j >> 1) : rot + r.ID >> 1) % nRound];   // in1
                    else if (nf > 0 && (j & 1) == 0) s = freeS[q % nf];
                    else s = nNews > 0 && !fresh ? newsS[(rot + r.ID) % nNews] : q % n;
                    if (Mem.info[s] == 0) continue;
                    msg = Mem.owner[s] == 0 ? freeMsg(s) : ruinMsg(s);
                }
                if (!G.rc.canSendMessage(r.location)) break;   // ne01
                G.rc.sendMessage(r.location, msg);
                sent++;
            }
        }
        if (rs.length > 0 && q0 >= 0) serveAt = (q0 + 1 + serveAt) % rs.length;   // in1: go on there next turn
        inReach = now;
        wasReach = was;
        nReach = nIn;
        rot++;
        // lc25el: news first: ruins and claims, then sector claims, then seen cells this tower has not passed on yet
        boolean ruinNews = true;
        int mapNews = G.BIG ? 3 : 0;
        for (int j = 0; j < 3 + (3 - mapNews) && G.rc.canBroadcastMessage() && Clock.getBytecodesLeft() > 2500; j++) {   // ne05
            int msg = 0;
            if (j == 0) {   // in1: before, one fact in (ruins + 1), and only when there was no other news: at round 230 four of five new units heard of no symmetry
                int c = symMsg();
                if (c != symCast && (Mem.base != null || (Mem.sym & Mem.sym - 1) == 0)) { symCast = c; msg = c; }
            }
            if (msg == 0 && ruinNews) msg = castNews();
            if (msg == 0) {
                ruinNews = false;
                if (mapNews > 0 && (msg = mapNews()) != 0) mapNews--;
            }
            if (msg == 0) {
                int s = (G.round * 3 + j) % (n + 1 + (G.BIG ? Mem.NW : 0));
                msg = s > n ? (Mem.cellSeen[s - n - 1] != 0 ? cellMsg(s - n - 1) : 0)
                        : (s == n ? symMsg() : (Mem.info[s] > 0 ? ruinMsg(s) : 0));
            }
            if (msg != 0 && G.rc.canBroadcastMessage()) G.rc.broadcastMessage(msg);   // ne05
        }
    }
}
