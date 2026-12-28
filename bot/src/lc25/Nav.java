package lc25;

import battlecode.common.*;

/** Movement only: how to get from here to a target. Where to go is decided by Jobs, never here.
 *
 *  lc25be, pathing v2 (sources in bots/lc25/tests/nav_plan.md). The game comes in through three hooks only: blocked()
 *  (walls and ruins in memory, known enemy tower range), stepCost() (paint) and G.rc.canMove (units on a tile).
 *  The rest is plain grid navigation and can move to another year.
 *  - A "carrot" runs bug navigation ahead of the unit on the remembered map: walls and ruins block, unseen tiles are
 *    open, units never block (a unit treated as a wall breaks bug navigation: Om Nom, BC25). The tiles it walks are
 *    the unit's path for the next few turns.
 *  - First wall contact: both hands are tried a few steps and the one that gets off the wall, or else ends nearer
 *    the target, is taken (Generalized Stroke's Theorem, BC26).
 *  - It leaves the wall once nearer than where it hit it with a free step toward the target. The same tile and
 *    heading twice while following is a real cycle: switch hand; a cycle with both hands: unreachable (an event,
 *    no round count). The target inside a known enemy tower's range: the carrot stops at the edge of the range.
 *  - The unit steps onto the farthest path tile it can reach (cuts the corners of the wall-hugging path); a unit on
 *    the path is passed by a free tile that touches a later path tile; else it waits. An ally coming the other way
 *    along the path (seen from where it came from): the higher-ranked heading has the right of way (east-ish and
 *    south first), the other holds or backs off, so a column meeting another head-on backs out together. Blocked two
 *    turns by an ally with a higher id: step out of its way (up to three times); four turns by anyone: step aside now
 *    and then at random; eight turns: that tile counts as a wall for 20 rounds.
 *  - A target that moved two tiles or less keeps the state (Lorem Ipsum, BC26). */
public class Nav {
    static MapLocation dest;
    static boolean avoidTowers = true;
    static boolean following;      // the carrot is following a wall (the movement test bot reads it)
    static boolean unreachable;    // the carrot went round with both hands: dest cannot be reached from here
    static int unreachableRound;
    static boolean atEdge;         // the carrot stopped at the edge of an enemy tower's range short of dest

    static final int[] DX = {0, 1, 1, 1, 0, -1, -1, -1};
    static final int[] DY = {1, 1, 0, -1, -1, -1, 0, 1};
    static final Direction[] DIR = {Direction.NORTH, Direction.NORTHEAST, Direction.EAST, Direction.SOUTHEAST,
            Direction.SOUTH, Direction.SOUTHWEST, Direction.WEST, Direction.NORTHWEST};
    static final int AHEAD = 4;       // path tiles kept ahead of the unit
    static final int HAND_SIM = 10;   // steps each hand is tried at the first wall contact

    static final int MAX_STEPS = 10;  // carrot steps per turn

    // the path: tiles head .. tail-1 in a ring of 64; the unit stands on tile head-1 or next to the path. With each
    // tile the carrot's state after reaching it, so a tile later seen to be a wall rolls the carrot back to the tile
    // before it with the same hand and wall: a re-plan from scratch picks a hand anew each time and swings in pockets
    static int[] px = new int[64], py = new int[64], pst = new int[64], phd = new int[64], pmk = new int[64];
    static int head, tail;
    // the carrot
    static int cx, cy, hitD, fdir;
    static boolean rightHand, switched, handSet;
    static long[] seen;
    static int[] seenW = new int[160];
    static int nSeen;
    static int nAvoid;   // known enemy towers whose range is kept out of this turn (0: none, or avoidance off)
    // units in the way
    static int blockedTurns, yields, lastBlocker;
    // allies near me (in the 8x8 window): where each stands and where it came from on its last move, keyed by id & 63,
    // to tell an ally coming the other way along my path from one going my way (round a U-turn, too)
    // (4 slots from a hash of the id, the one seen longest ago is reused: ids taken mod 64 clash at a few units)
    static int[] trId = new int[64], trX = new int[64], trY = new int[64], trPX = new int[64], trPY = new int[64],
            trR = new int[64], trS = new int[64];
    // right of way where two units meet head-on: the higher-ranked heading goes on. Opposite headings always rank
    // differently (east-ish and south over west-ish and north), and a column shares its heading, so the column that
    // gives way backs out together
    static final int[] RANK = {0, 5, 6, 7, 8, 1, 2, 3};
    static boolean giveWay, jam, guess;
    static int onJ, onDir;       // path index of the ally headOn() found, and the way it is (taken to be) heading
    static boolean anyUnit;
    static int deferHit;   // turns a wall contact waited for bytecodes to try both hands   // a unit other than me in this turn's 8x8 window
    static int checkedVer = -1;   // Mem.wallVer the path was last checked against
    static int[] tmpX = new int[4], tmpY = new int[4], tmpUntil = new int[4];
    static int tmpLast;
    static int nReset, nRoll;   // DEV
    static char why = '.';   // DEV: what the last move step did

    // ---------------- game hooks ----------------

    static boolean wall(int x, int y) {
        if (x < 0 || y < 0 || x >= G.W || y >= G.H) return true;
        int c = Mem.tile[y * G.W + x] & 7;
        return c == Mem.WALL || c == Mem.RUIN;
    }

    static boolean avoid(int x, int y) {
        for (int k = nAvoid; --k >= 0; ) {
            MapLocation e = Mem.et[k];
            int dx = x - e.x, dy = y - e.y;
            if (dx * dx + dy * dy <= Mem.etr[k]) return true;
        }
        return false;
    }

    /** lc25cc: a kept-out tower range holds both (x, y) and the destination */
    static boolean edgeOfDest(int x, int y) {
        int tx = dest.x, ty = dest.y;
        for (int k = nAvoid; --k >= 0; ) {
            MapLocation e = Mem.et[k];
            int r2 = Mem.etr[k], dx = x - e.x, dy = y - e.y, ex = tx - e.x, ey = ty - e.y;
            if (dx * dx + dy * dy <= r2 && ex * ex + ey * ey <= r2) return true;
        }
        return false;
    }

    static boolean extra;   // this turn there are tower ranges to keep out of or temporary walls

    static boolean blocked(int x, int y) {
        if (x < 0 || y < 0 || x >= G.W || y >= G.H) return true;
        int c = Mem.tile[y * G.W + x] & 7;
        if (c == Mem.WALL || c == Mem.RUIN) return true;
        return extra && blockedExtra(x, y);
    }

    static boolean blockedExtra(int x, int y) {
        if (nAvoid > 0 && avoid(x, y)) return true;
        if (tmpLast > G.round) for (int k = 4; --k >= 0; ) if (tmpUntil[k] > G.round && tmpX[k] == x && tmpY[k] == y) return true;
        return false;
    }

    static int stepCost(int x, int y) {
        int c = Mem.tile[y * G.W + x] & 7;
        if (c == Mem.ENEMY) return 6;
        if (c == Mem.EMPTY || c == Mem.UNK) return 2;
        return 0;
    }

    static int stepCost(MapLocation n) {
        return stepCost(n.x, n.y);
    }

    static boolean safe(MapLocation l) {
        if (!avoidTowers) return true;
        for (int k = Mem.net; --k >= 0; ) if (l.distanceSquaredTo(Mem.et[k]) <= Mem.etr[k]) return false;
        return true;
    }

    static boolean inTowerRange(MapLocation l) {
        for (int k = Mem.net; --k >= 0; ) if (l.distanceSquaredTo(Mem.et[k]) <= Mem.etr[k]) return true;
        return false;
    }

    // ---------------- grid helpers ----------------

    /** the direction index of a vector, 8 sectors like MapLocation.directionTo */
    static int dirTo(int dx, int dy) {
        int ax = dx < 0 ? -dx : dx, ay = dy < 0 ? -dy : dy;
        if (ax * 5 > ay * 12) return dx > 0 ? 2 : 6;
        if (ay * 5 > ax * 12) return dy > 0 ? 0 : 4;
        if (dx > 0) return dy > 0 ? 1 : 3;
        return dy > 0 ? 7 : 5;
    }

    /** the best of straight and the two 45-degree turns that gets strictly nearer, paint as tie-break; -1 if none */
    static int greedy(int x, int y, int d, int cur) {
        int tx = dest.x, ty = dest.y, best = -1, bs = 1 << 30;
        for (int k = 3; --k >= 0; ) {
            int dd = k == 2 ? d : (k == 1 ? (d + 7) & 7 : (d + 1) & 7);
            int nx = x + DX[dd], ny = y + DY[dd];
            if (blocked(nx, ny)) continue;
            int ex = tx - nx, ey = ty - ny;
            int nd = ex * ex + ey * ey;
            if (nd >= cur) continue;
            int s = nd * 4 + stepCost(nx, ny);
            if (s < bs) { bs = s; best = dd; }
        }
        return best;
    }

    static void push(int x, int y, int key) {
        int i = tail & 63;
        px[i] = x;
        py[i] = y;
        pst[i] = (following ? 1 : 0) | (rightHand ? 2 : 0) | (switched ? 4 : 0) | (fdir << 3);
        phd[i] = hitD;
        pmk[i] = key;
        tail++;
        cx = x;
        cy = y;
    }

    /** a tile and the step taken from it while following, seen; false the second time (a real cycle) */
    static boolean mark(int i) {
        if (seen == null) seen = new long[(G.W * G.H * 8 + 63) >> 6];
        int w = i >> 6;
        long b = 1L << (i & 63);
        if ((seen[w] & b) != 0) return false;
        if (seen[w] == 0) {
            if (nSeen < 160) seenW[nSeen] = w;
            nSeen++;
        }
        seen[w] |= b;
        return true;
    }

    static void clearSeen() {
        if (seen == null) return;
        if (nSeen > 160) java.util.Arrays.fill(seen, 0L);
        else for (int k = nSeen; --k >= 0; ) seen[seenW[k]] = 0;
        nSeen = 0;
    }

    /** start over toward t from here; toward the same target the next wall contact keeps the hand it had */
    static void reset(MapLocation t) {
        handSet = dest != null && dest.equals(t) && head > 0;
        dest = t;
        following = false;
        switched = false;
        unreachable = false;
        atEdge = false;
        clearSeen();
        blockedTurns = 0;
        head = tail = 0;
        push(G.here.x, G.here.y, -1);
        head = 1;
        nReset++;
    }

    /** tile j turned out blocked: drop it and the tiles after it, the carrot goes on from tile j-1 as it was there */
    static void rollback(int j) {
        for (int k = tail; --k >= j; ) {
            int key = pmk[k & 63];
            if (key >= 0) seen[key >> 6] &= ~(1L << (key & 63));
        }
        tail = j;
        int i = (j - 1) & 63, s = pst[i];
        cx = px[i];
        cy = py[i];
        following = (s & 1) != 0;
        rightHand = (s & 2) != 0;
        switched = (s & 4) != 0;
        fdir = s >> 3;
        hitD = phd[i];
        unreachable = false;
        atEdge = false;
        nRoll++;
    }

    // ---------------- the carrot ----------------

    /** the hand to follow with: the one that gets off the wall within HAND_SIM steps over seen tiles, else ends
     *  nearer. Unseen tiles count as open, so a wall seen only in part seems to end just out of sight on both sides:
     *  getting off it through an unseen tile counts the same for both hands, and a tie goes to the hand that heads
     *  into more open map (walls often run into the map edge), then to a coin. */
    static boolean chooseHand(int d) {
        int tx = dest.x, ty = dest.y;
        int sR = 0, sL = 0;
        for (int hnd = 2; --hnd >= 0; ) {
            boolean right = hnd == 1;
            int x = cx, y = cy, f = right ? (d + 6) & 7 : (d + 2) & 7, score = 1 << 29;
            boolean unseen = false;
            for (int st = 0; st < HAND_SIM; st++) {
                int c = right ? (f + 2) & 7 : (f + 6) & 7;
                int i = 8;
                while (--i >= 0 && blocked(x + DX[c], y + DY[c])) c = right ? (c + 7) & 7 : (c + 1) & 7;
                if (i < 0) break;
                x += DX[c];
                y += DY[c];
                f = c;
                if ((Mem.tile[y * G.W + x] & 7) == Mem.UNK) unseen = true;
                int ex = tx - x, ey = ty - y, cur = ex * ex + ey * ey;
                if (cur < hitD) {
                    int g = greedy(x, y, dirTo(ex, ey), cur);
                    if (g >= 0) {
                        if ((Mem.tile[(y + DY[g]) * G.W + x + DX[g]] & 7) == Mem.UNK) unseen = true;
                        score = unseen ? 500 : st;
                        break;
                    }
                }
                score = 1000 + cur;
            }
            if (right) sR = score;
            else sL = score;
        }
        int rR = room((d + 6) & 7), rL = room((d + 2) & 7);
        if (sR != sL) return sR < sL;
        if (rR != rL) return rR > rL;
        return G.rand(2) == 0;
    }

    /** tiles from the carrot to the map edge heading f */
    static int room(int f) {
        int rx = DX[f] > 0 ? G.W - 1 - cx : (DX[f] < 0 ? cx : 99), ry = DY[f] > 0 ? G.H - 1 - cy : (DY[f] < 0 ? cy : 99);
        return rx < ry ? rx : ry;
    }

    /** one carrot step; false when it cannot go on (at or next to the target, at a tower range's edge, unreachable) */
    static boolean carrotStep() {
        int tx = dest.x, ty = dest.y;
        int ex = tx - cx, ey = ty - cy;
        if (ex == 0 && ey == 0) return false;
        if (ex >= -1 && ex <= 1 && ey >= -1 && ey <= 1 && blocked(tx, ty)) return false;   // nobody can stand on it
        int d = dirTo(ex, ey), cur = ex * ex + ey * ey;
        if (!following) {
            int b = greedy(cx, cy, d, cur);
            if (b >= 0) { push(cx + DX[b], cy + DY[b], -1); return true; }
            int sx = cx + DX[d], sy = cy + DY[d];
            // as near as the tower lets us, when the destination is inside the range that keeps us out; any other
            // range across the straight line is gone round like a wall (lc25cc: lc25cb stopped at every range's edge,
            // so a target behind a tower's range parked units there for good, 50-200 turns on Castle and Portal)
            if (nAvoid > 0 && !wall(sx, sy) && avoid(sx, sy) && edgeOfDest(sx, sy)) { atEdge = true; return false; }
            // a new wall: trying both hands costs up to ~5000 bytecodes, so on a heavy turn stop here and try on a
            // lighter one (every other turn scans less); after two such turns pick a hand at random
            boolean sim = Clock.getBytecodesLeft() > 8000;   // lc25
            deferHit = 0;
            following = true;
            hitD = cur;
            if (handSet) handSet = false;   // just restarted toward the same target: keep the hand it had
            else rightHand = sim ? chooseHand(d) : G.rand(2) == 0;
            fdir = rightHand ? (d + 6) & 7 : (d + 2) & 7;
            clearSeen();
        } else if (cur < hitD) {
            int b = greedy(cx, cy, d, cur);
            if (b >= 0) { following = false; push(cx + DX[b], cy + DY[b], -1); return true; }
        }
        int c = rightHand ? (fdir + 2) & 7 : (fdir + 6) & 7;
        for (int i = 8; --i >= 0; ) {
            int nx = cx + DX[c], ny = cy + DY[c];
            if (!blocked(nx, ny)) {
                int key = ((cy * G.W + cx) << 3) | c;
                if (!mark(key)) {
                    if (switched) { unreachable = true; unreachableRound = G.round; return false; }
                    switched = true;
                    rightHand = !rightHand;
                    fdir = (fdir + 4) & 7;
                    clearSeen();
                    return true;
                }
                fdir = c;
                push(nx, ny, key);
                return true;
            }
            c = rightHand ? (c + 7) & 7 : (c + 1) & 7;
        }
        unreachable = true;   // boxed in
        unreachableRound = G.round;
        return false;
    }

    // ---------------- local BFS around units (Om Nom BC25: bug on the map, BFS in sight; bit board like GST BC26) ----------------

    // an 8x8 window as one long: bit r*8+b is x = wx+b, y = wy+r; it reaches 4 tiles toward the carrot, 3 away from it
    static int wx, wy;
    /** lc25du: the allies (units and towers) in the window, freeMask's bits; each one within r2 2 of where a unit ends
     *  its turn costs it a paint (two on enemy paint) */
    static long allies;
    static final long NOT_C0 = 0xFEFEFEFEFEFEFEFEL, NOT_C7 = 0x7F7F7F7F7F7F7F7FL;

    /** free tiles of the window: no wall, ruin, unit, kept-out tower range or temporary wall */
    static long freeMask() {
        int hx = G.here.x, hy = G.here.y, W = G.W, H = G.H;
        int x0 = cx < hx ? hx - 4 : hx - 3, y0 = cy < hy ? hy - 4 : hy - 3;
        wx = x0;
        wy = y0;
        // units first: none in the window, no BFS needed (the allies' moves are tracked either way)
        RobotInfo[] rs = Mem.robots;
        long um = 0, al = 0;
        for (int k = rs.length; --k >= 0; ) {
            RobotInfo q = rs[k];
            MapLocation l = q.location;
            int r = l.y - y0, b = l.x - x0;
            if (r >= 0 && r < 8 && b >= 0 && b < 8) {
                um |= 1L << ((r << 3) | b);
                if (q.team == G.me) {
                    al |= 1L << ((r << 3) | b);
                    int id = q.ID, i = (id * 0x9E3779B1) >>> 26, sl = -1, old = 1 << 30;
                    for (int c = 4; --c >= 0; i = (i + 1) & 63) {
                        if (trId[i] == id) { sl = i; break; }
                        if (trS[i] < old) { old = trS[i]; sl = i | 64; }
                    }
                    i = sl & 63;
                    trS[i] = G.round;
                    if (sl >= 64) {
                        trId[i] = id;
                        trPX[i] = -1;
                        trR[i] = G.round;
                    } else if (trX[i] != l.x || trY[i] != l.y) {
                        trPX[i] = trX[i];
                        trPY[i] = trY[i];
                        trR[i] = G.round;
                    }
                    trX[i] = l.x;
                    trY[i] = l.y;
                }
            }
        }
        anyUnit = (um & ~(1L << (((hy - y0) << 3) | (hx - x0)))) != 0;   // not counting me
        allies = al;
        if (!anyUnit) return 0;
        int lim = W - x0 < 8 ? (1 << (W - x0)) - 1 : 0xFF;
        long[] bw = Mem.bbWall;
        long m = 0;
        for (int r = 8; --r >= 0; ) {
            int y = y0 + r;
            if (y < 0 || y >= H) continue;
            long v = ~bw[y];
            m |= ((x0 >= 0 ? v >>> x0 : v << -x0) & lim) << (r << 3);
        }
        m &= ~um;
        for (int k = nAvoid; --k >= 0; ) {
            MapLocation e = Mem.et[k];
            int r2 = Mem.etr[k];
            for (int r = 8; --r >= 0; ) {
                int dy = y0 + r - e.y, rem = r2 - dy * dy;
                if (rem < 0) continue;
                int sp = 0;
                while ((sp + 1) * (sp + 1) <= rem) sp++;
                int b0 = e.x - sp - x0, b1 = e.x + sp - x0;
                if (b1 < 0 || b0 > 7) continue;
                if (b0 < 0) b0 = 0;
                if (b1 > 7) b1 = 7;
                m &= ~((long) (((1 << (b1 - b0 + 1)) - 1) << b0) << (r << 3));
            }
        }
        if (tmpLast > G.round) for (int k = 4; --k >= 0; ) if (tmpUntil[k] > G.round) {
            int r = tmpY[k] - y0, b = tmpX[k] - x0;
            if (r >= 0 && r < 8 && b >= 0 && b < 8) m &= ~(1L << ((r << 3) | b));
        }
        return m;
    }

    /** BFS from the carrot over the free tiles of the window until it reaches a tile next to the unit that it can
     *  step onto: that direction | (steps of the route through it) << 4; -1 if none. About 30 bytecodes a layer. */
    static int bfs(long free) throws GameActionException {
        int ur = G.here.y - wy, ub = G.here.x - wx;
        int gr = cy - wy, gb = cx - wx;
        if (gr < 0 || gr > 7 || gb < 0 || gb > 7) return -1;
        long me = 1L << ((ur << 3) | ub);
        long hm = me | ((me << 1) & NOT_C0) | ((me >>> 1) & NOT_C7);
        long nb = (hm | (hm << 8) | (hm >>> 8)) & ~me;
        long f = 1L << ((gr << 3) | gb), v;
        int ddx = dest.x - cx, ddy = dest.y - cy;
        if (ddx >= -1 && ddx <= 1 && ddy >= -1 && ddy <= 1 && blocked(dest.x, dest.y)) {
            // the carrot is at the end, next to a destination nobody stands on (a ruin, a tower): any free tile next
            // to it will do, so a teammate on the carrot's tile does not hold me up
            int dr = dest.y - wy, db = dest.x - wx;
            for (int k = 8; --k >= 0; ) {
                int r = dr + DY[k], b = db + DX[k];
                if (r >= 0 && r < 8 && b >= 0 && b < 8) f |= (1L << ((r << 3) | b)) & free;
            }
        }
        v = f;
        for (int len = 1; len <= 20; len++) {
            if (len >= 4 && Clock.getBytecodesLeft() < 3000) return -1;   // lc25
            if ((f & nb) != 0) {
                int best = -1, bs = 1 << 30, hx = G.here.x, hy = G.here.y;
                for (int d = 8; --d >= 0; ) {
                    int bi = ((ur + DY[d]) << 3) | (ub + DX[d]);
                    if (((f >>> bi) & 1) == 0 || !G.rc.canMove(DIR[d])) continue;
                    int nx = hx + DX[d], ny = hy + DY[d], ex = cx - nx, ey = cy - ny;
                    // lc25du: the paint this step loses at the end of the turn to allies next to it, as tie-break
                    // among equally short routes (40% of our moving turns ended next to an ally, the champion's 27%;
                    // on 584 moving turns a game an equally near step would have lost less, 812 paint)
                    long m = 1L << bi, hm2 = m | ((m << 1) & NOT_C0) | ((m >>> 1) & NOT_C7);
                    int a = 0;
                    for (long x = allies & (hm2 | (hm2 << 8) | (hm2 >>> 8)); x != 0; x &= x - 1) a++;
                    int sc = (stepCost(nx, ny) + ((Mem.tile[ny * G.W + nx] & 7) == Mem.ENEMY ? 4 * a : 2 * a)) * 64 + ex * ex + ey * ey;
                    if (sc < bs) { bs = sc; best = d; }
                }
                if (best >= 0) return best | (len << 4);
            }
            long h = f | ((f << 1) & NOT_C0) | ((f >>> 1) & NOT_C7);
            f = (h | (h << 8) | (h >>> 8)) & free & ~v;
            if (f == 0) return -1;
            v |= f;
        }
        return -1;
    }

    // ---------------- the unit ----------------

    static void move(Direction d) throws GameActionException {
        // a turn that ran past the bytecode limit resumes next round with stale checks: test again
        if (Clock.getBytecodesLeft() < 200 || !G.rc.canMove(d)) return;   // lc25
        G.rc.move(d);
        G.here = G.rc.getLocation();
    }

    /** one step toward t; returns true if moved */
    static boolean goTo(MapLocation t) throws GameActionException {
        if (t == null || !G.rc.isMovementReady()) return false;
        MapLocation h = G.here;
        if (h.equals(t)) return false;
        if (Clock.getBytecodesLeft() < 1500) return greedy(t);   // lc25
        nAvoid = Mem.net > 0 && avoidTowers && !inTowerRange(h) ? Mem.net : 0;   // inside a tower's range: get out by any way
        extra = nAvoid > 0 || tmpLast > G.round;
        if (dest == null) reset(t);
        else if (!dest.equals(t)) {
            int dx = dest.x - t.x, dy = dest.y - t.y;
            if (dx > 2 || dx < -2 || dy > 2 || dy < -2) reset(t);
            else if (unreachable) reset(t);
            else { dest = t; atEdge = false; }
        } else if (unreachable && G.round - unreachableRound > 20) reset(t);   // a tower that blocked the way may be gone
        int hx = h.x, hy = h.y;
        // where am I along the path: the latest tile I stand on or next to, else the nearest one (my way round units
        // can run 2+ tiles beside a wall-hugging path)
        int at = -1, near = 99, lo = head - 2 < 0 ? 0 : head - 2, hi = head + 10 < tail ? head + 10 : tail;
        for (int j = hi; --j >= lo; ) {
            int dx = px[j & 63] - hx, dy = py[j & 63] - hy;
            if (dx < 0) dx = -dx;
            if (dy < 0) dy = -dy;
            int c = dx > dy ? dx : dy;
            if (c <= 1) { at = c == 0 ? j + 1 : j; near = c; break; }
            if (c < near) { near = c; at = j; }
        }
        if (near > AHEAD) reset(t);   // lost the path
        else head = at;
        // the tiles ahead against what memory knows now (a wall seen, a tower found): only when there is news
        if (Mem.wallVer != checkedVer || extra) {
            checkedVer = Mem.wallVer;
            for (int j = head < 1 ? 1 : head; j < tail; j++) if (blocked(px[j & 63], py[j & 63])) { rollback(j); break; }
        }
        if (unreachable && tmpLast > G.round) { tmpLast = 0; tmpUntil[0] = tmpUntil[1] = tmpUntil[2] = tmpUntil[3] = 0; reset(t); }
        // the carrot runs up to AHEAD tiles (king moves) ahead of me
        for (int k = MAX_STEPS; --k >= 0 && tail - head < 16 && cx - hx < AHEAD && hx - cx < AHEAD && cy - hy < AHEAD
                && hy - cy < AHEAD && Clock.getBytecodesLeft() > 4000 && carrotStep(); ) ;   // lc25
        if (cx == hx && cy == hy) {   // at the end of the path (target, edge of a tower range, unreachable)
            // lc25ca: or the carrot could not run (the turn is nearly out of bytecodes, typically right after a new
            // target cleared the path): a plain step toward the target beats standing (0.4% of unit-turns stood so)
            if (!unreachable && !atEdge && Clock.getBytecodesLeft() <= 4000 && h.distanceSquaredTo(t) > 2) return greedy(t);   // lc25
            return false;
        }
        // the shortest way to the carrot round the units in sight; a long way round only after waiting two turns
        // (the unit in front usually moves on)
        int via = -1;
        anyUnit = false;
        if (Mem.robots != null && Clock.getBytecodesLeft() > 6500) {   // lc25
            long free = freeMask();
            if (anyUnit) via = bfs(free);   // no unit in the window: the path step is as good
            if (via >= 0 && ((via >> 4) <= tail - head + 3 || blockedTurns >= 2)) {
                move(DIR[via & 15]);
                blockedTurns = 0;
                why = 'b';
                return true;
            }
        }
        // no short way round. An ally coming the other way along my path: the one without the right of way holds,
        // or backs off when the path tiles between are all taken; the one with it waits, no shuffling
        RobotInfo on = anyUnit && Clock.getBytecodesLeft() > 3200 ? headOn() : null;   // lc25
        if (on != null && guess) {   // only a guess: give way at most twice, else wait as for anyone
            if (on.ID != lastBlocker) { lastBlocker = on.ID; yields = 0; }
            if (!giveWay || yields >= 2) on = null;
        }
        if (on != null && blockedTurns >= 4) on = null;   // a head-on that does not clear (the one giving way is
                                                          // wedged): wait as for anyone
        if (on != null && giveWay) {
            if (guess) yields++;
            why = guess ? (jam ? 'Q' : 'q') : (jam ? 'G' : 'g');
            if (!jam) {   // hold here and let it come through
                blockedTurns = 1;
                return false;
            }
            if (stepAside(on.location, 0)) {
                blockedTurns = 1;
                return true;
            }
            blockedTurns++;
            return false;
        }
        // else the farthest path tile next to me I can step onto
        for (int j = tail; --j >= head; ) {
            int dx = px[j & 63] - hx, dy = py[j & 63] - hy;
            if (dx < -1 || dx > 1 || dy < -1 || dy > 1) continue;
            Direction dir = DIR[dirTo(dx, dy)];
            if (G.rc.canMove(dir)) {
                move(dir);
                head = j + 1;
                blockedTurns = 0;
                why = 'p';
                return true;
            }
        }
        // waiting: who is in the way (on the next path tile, else toward the carrot)
        blockedTurns++;
        MapLocation n = null;
        for (int j = tail; --j >= head && n == null; ) {
            int dx = px[j & 63] - hx, dy = py[j & 63] - hy;
            if (dx >= -1 && dx <= 1 && dy >= -1 && dy <= 1) n = new MapLocation(px[j & 63], py[j & 63]);
        }
        if (n == null) n = h.add(DIR[dirTo(cx - hx, cy - hy)]);
        RobotInfo r = G.rc.canSenseLocation(n) ? G.rc.senseRobotAtLocation(n) : null;
        why = on != null ? 'O' : 'W';
        if (r == null) {
            why = 'N';
            if (blockedTurns >= 3) reset(t);   // nobody in the way and still no step: the path is lost
            return false;
        }
        if (on == null) {
            // a moving ally with a higher id: step out of its way (PIBT-like); anyone: now and then at random
            if (r.ID != lastBlocker) { lastBlocker = r.ID; yields = 0; }
            boolean yieldNow = r.team == G.me && !r.type.isTowerType() && r.ID > G.id && blockedTurns >= 2 && yields < 3;
            if (yieldNow || (blockedTurns >= 4 && G.rand(3) == 0)) {
                if (stepAside(r.location, 0)) {
                    why = yieldNow ? 'I' : 'R';
                    if (yieldNow) yields++;
                    blockedTurns = 1;   // blocked again next turn: give way again at once
                    return true;
                }
            }
        }
        if (blockedTurns >= 8) {   // someone parked there: count the tile as a wall for a while
            int k = G.round & 3;
            tmpX[k] = n.x;
            tmpY[k] = n.y;
            tmpUntil[k] = G.round + 20;
            if (tmpUntil[k] > tmpLast) tmpLast = tmpUntil[k];
            blockedTurns = 0;
        }
        return false;
    }

    /** lc25ca: one step that gets strictly nearer t (straight, then the two 45-degree turns), off walls, ruins and
     *  tower ranges; about 150 bytecodes */
    static boolean greedy(MapLocation t) throws GameActionException {
        MapLocation h = G.here;
        int d0 = h.distanceSquaredTo(t), di = dirTo(t.x - h.x, t.y - h.y);
        for (int k = 0; k < 3; k++) {
            int dd = k == 0 ? di : (k == 1 ? (di + 1) & 7 : (di + 7) & 7);
            int nx = h.x + DX[dd], ny = h.y + DY[dd], ex = t.x - nx, ey = t.y - ny;
            if (ex * ex + ey * ey >= d0 || blocked(nx, ny) || !G.rc.canMove(DIR[dd])) continue;
            move(DIR[dd]);
            why = 'y';
            return true;
        }
        return false;
    }

    /** the first ally along my path ahead (in sight, in the window) that came toward me along it, or null. Sets
     *  giveWay: it has the right of way (my heading ranks below its last move), and jam: the path tiles between it
     *  and me are all taken, so holding still does not clear its way */
    static RobotInfo headOn() throws GameActionException {
        int hx = G.here.x, hy = G.here.y, my = -1;
        jam = true;
        for (int j = head, e = Math.min(tail, head + 6); j < e; j++) {
            int x = px[j & 63], y = py[j & 63], dx = x - hx, dy = y - hy;
            if (dx * dx + dy * dy > 20 || y < wy || y > wy + 7 || x < wx || x > wx + 7) break;
            if (my < 0) {
                my = dirTo(dx, dy);
                if (dx < -1 || dx > 1 || dy < -1 || dy > 1) jam = false;
            }
            MapLocation ml = new MapLocation(x, y);   // ne01
            if (!G.rc.canSenseLocation(ml)) break;
            RobotInfo q = G.rc.senseRobotAtLocation(ml);
            if (q == null) {
                jam = false;
                continue;
            }
            if (q.team != G.me || q.type.isTowerType()) return null;
            int id = q.ID, i = (id * 0x9E3779B1) >>> 26;
            if (trId[i] != id && trId[i = (i + 1) & 63] != id && trId[i = (i + 1) & 63] != id && trId[i = (i + 1) & 63] != id) continue;
            if (trPX[i] >= 0 && G.round - trR[i] <= 4) {
                int ox = trPX[i], oy = trPY[i], k = j + 1, f = Math.min(tail, j + 4);
                while (k < f && (px[k & 63] != ox || py[k & 63] != oy)) k++;
                if (k == f) continue;   // came along my path the same way (or from the side): not head-on
                int dm = dirTo(x - ox, y - oy);
                giveWay = RANK[my] < RANK[dm] || (RANK[my] == RANK[dm] && G.id < q.ID);
                guess = false;
                onJ = j;
                onDir = dm;
                return q;
            }
            // standing on my next tile three rounds: it may be waiting for me to clear (it turned round where it
            // stood, so its last move says nothing): take it as coming my way
            if (j == head && jam && G.round - trR[i] >= 3) {
                giveWay = RANK[my] < RANK[onDir = (my + 4) & 7];
                guess = true;
                onJ = j;
                return q;
            }
        }
        return null;
    }

    /** window bits of where a unit at path tile j coming my way walks: my path from my next tile to it, and on from
     *  it straight ahead the way it heads (past me: where it goes after my tile is not known, straight is likeliest) */
    static long laneMask(int j, MapLocation o, int d) {
        long m = 0;
        for (int k = head; k <= j; k++) {
            int r = py[k & 63] - wy, b = px[k & 63] - wx;
            if (r >= 0 && r < 8 && b >= 0 && b < 8) m |= 1L << ((r << 3) | b);
        }
        int x = o.x, y = o.y;
        for (int k = 5; --k >= 0; ) {
            x += DX[d];
            y += DY[d];
            int r = y - wy, b = x - wx;
            if (r < 0 || r > 7 || b < 0 || b > 7) break;
            m |= 1L << ((r << 3) | b);
        }
        return m;
    }

    /** get out of the way of a unit at b: a free tile off its lane (window bits) first, then the farthest from it,
     *  wider spots first */
    static boolean stepAside(MapLocation b, long lane) throws GameActionException {
        if (Clock.getBytecodesLeft() < 1500) return false;   // lc25
        MapLocation h = G.here;
        int best = -1, bs = -1 << 30;
        for (int di = 8; --di >= 0; ) {
            if (!G.rc.canMove(DIR[di])) continue;
            int nx = h.x + DX[di], ny = h.y + DY[di];
            if (blocked(nx, ny)) continue;
            int ex = nx - b.x, ey = ny - b.y;
            int open = (wall(nx + 1, ny) ? 0 : 1) + (wall(nx - 1, ny) ? 0 : 1) + (wall(nx, ny + 1) ? 0 : 1)
                    + (wall(nx, ny - 1) ? 0 : 1);
            int s = (ex * ex + ey * ey) * 16 + open * 2 - stepCost(nx, ny) + G.rand(2);
            int r = ny - wy, c = nx - wx;
            if (lane != 0 && r >= 0 && r < 8 && c >= 0 && c < 8 && ((lane >>> ((r << 3) | c)) & 1) != 0) s -= 1 << 12;
            if (s > bs) { bs = s; best = di; }
        }
        if (best < 0) return false;
        move(DIR[best]);
        return true;
    }

    static String dbg() {
        return (following ? (rightHand ? "R" : "L") : "-") + (switched ? "s" : "") + (unreachable ? "U" : "") + (atEdge ? "E" : "")
                + " y" + why + " p" + (tail - head) + " r" + nReset + " b" + nRoll + " w" + blockedTurns;
    }

    /** step away from a point (used to leave tower range or flee) */
    static boolean away(MapLocation from) throws GameActionException {
        if (!G.rc.isMovementReady()) return false;
        MapLocation h = G.here;
        Direction best = null;
        int bs = -1;
        for (Direction c : G.DIRS) {
            if (!G.rc.canMove(c)) continue;
            MapLocation n = h.add(c);
            int s = n.distanceSquaredTo(from) * 4 - stepCost(n);
            if (s > bs) { bs = s; best = c; }
        }
        if (best != null && bs > h.distanceSquaredTo(from) * 4 - stepCost(h)) { move(best); return true; }
        return false;
    }
}
