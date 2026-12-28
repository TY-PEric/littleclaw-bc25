package lc25;

import battlecode.common.*;

/** World model kept by each unit: tile memory, ruins and towers, map symmetry, and what it sensed this turn.
 *  Facts only, no preferences: the queries take every threshold as an argument.
 *  tile[y*W+x] packs: bits 0-2 code, bit 3 our mark (the centre of a resource pattern), bits 5+ ruin slot + 1. */
public class Mem {
    static final int UNK = 0, WALL = 1, RUIN = 2, EMPTY = 3, ALLY_P = 4, ENEMY = 5, ALLY_S = 6;
    static char[] tile;   // lc25eh health: char[] (values < 65536: code, mark, ruin slot << 5)

    static final int MAXR = 120;
    static MapLocation[] ruin = new MapLocation[MAXR];
    static int nRuin;
    static int[] owner = new int[MAXR];        // 0 no tower, 1 ally tower, 2 enemy tower
    static int[] ttype = new int[MAXR];        // 0 paint, 1 money, 2 defense
    static int[] tpaint = new int[MAXR];       // tower paint when last seen (ally towers)
    static int[] tpAt = new int[MAXR];         // lc25dv: the round tpaint was read off the tower itself (0: never)
    static int[] dirty = new int[MAXR];        // 1: enemy paint on this free ruin's pattern area (a soldier gave up)
    static int[] info = new int[MAXR];         // round this ruin was last seen or heard about
    static int[] changed = new int[MAXR];      // round its owner, type or dirty flag last changed
    static int[] sentAt = new int[MAXR];       // newest change already told to the tower we last talked to
    static int[] blockedUntil = new int[MAXR]; // soldiers skip this ruin until then
    static boolean[] blockDirty = new boolean[MAXR]; // lc25dd: that block came from leaving it for enemy paint
    static MapLocation ringSite;               // v1.9 supply, step 3: a level-2 ally money tower whose ring is unfinished
    static int ringSeen;                       // round ringSite was last checked
    static int[] noRb = new int[MAXR];         // v1.9 supply: ally tower is no rebuild target until then (level 2+: never)
    // lc25el claims: a soldier on a tower job tells the towers it passes which free ruin it goes to; they pass it on.
    // lc25ek against the champion on big maps (to round 200, a game): 18 of the 44 tower trips ended with nothing painted
    // because another soldier's tower stood there by then (172 turns of 677); before 15 of them a tower in reach of the
    // soldier could have known that somebody was on it. Here: the round of the newest claim, its steps / 2 (31: given
    // up), the round the claimant should be there, and the round the claim runs out for units that do not see the ruin
    static int[] clAt = new int[MAXR], clSt = new int[MAXR], clArr = new int[MAXR], clEnd = new int[MAXR];
    static int[] clCast = new int[MAXR], factCast = new int[MAXR];   // towers: newest claim / change already broadcast
    static int[] clBy = new int[MAXR];                              // towers: the unit it came from (0: another tower)

    static int arrival(int at, int st) {
        return at + st * 5 / 2 + 4;   // 2 steps per unit of st, 1.25 rounds a step
    }

    static void setClaim(int s, int at, int st) {
        clAt[s] = at;
        clSt[s] = st;
        clArr[s] = st == 31 ? 0 : arrival(at, st);
        clEnd[s] = st == 31 ? 0 : clArr[s] + Plan.CLAIM_WORK;
    }

    /** another soldier has free ruin s: leave it. Not if I would be there Plan.CLAIM_FIRST rounds before it, nor if I
     *  see the ruin and it should be there by now (then who stands there decides, as before) */
    static boolean claimed(int s, MapLocation l, int d) {
        if (clEnd[s] <= G.round || s == Comms.myS) return false;
        if (arrival(G.round, d >> 1) + Plan.CLAIM_FIRST <= clArr[s]) return false;
        return G.round < clArr[s] || G.here.distanceSquaredTo(l) > 20;
    }

    static int sym = 7, symReported = 7;       // bit0 rotation, bit1 mirror x, bit2 mirror y

    static int PAT_PAINT, PAT_MONEY, PAT_DEF, PAT_SRP; // bit 5*(dx+2)+(dy+2) set = secondary color

    // sensed this turn

    static RobotInfo[] robots;
    static int nAllyUnits, nEnemyUnits, nEnemyPaint, nEmptyNear;
    static RobotInfo nearestEnemyUnit, nearestEnemyTower;
    static MapLocation nearestEnemyPaint, nearestEmpty, nearestFreeRuin;

    // v1.13 economy module: the tile memory again as bit rows (bit x of row y), kept in step with tile[], so the
    // resource pattern search reads 13 rows instead of 169 tiles: not usable for a pattern (unknown, wall, ruin, enemy
    // paint), our secondary / primary paint, our secondary / primary marks
    static long[] bbBad, bbE, bbS, bbP;   // bbE: enemy paint (v1.13b front window)
    static int towerVer;                  // lc25cc: count of ruins whose owner changed in memory (Jobs.noWay retries on news)
    static int wallVer;                   // lc25be: count of walls and ruins learnt (the pathing re-checks its path on a change)
    static long[] bbWall;                 // lc25be: walls and ruins (never change back), for the pathing's local BFS
    static long[] bbR;                    // lc25el: ruins (tower or not)
    // lc25el: the centres of our resource patterns, begun or done: tiles of our secondary paint that carry our mark (free;
    // Soldier.buildSrp puts it there), and those of them that are active, as last seen
    static long[] bbK, bbC;
    // lc25el: free ruins, as last seen: our tiles on the 5x5 and the tower type they say (Pat.read; -1: it does not tell);
    // the slots of the free ruins in sight this turn
    static int[] stN = new int[MAXR], stT = new int[MAXR], stL = new int[MAXR], frS = new int[16];
    static int nFr;

    /** v1.13c: only the boards whose bit changes (rewriting all six cost about 80 bytecodes a tile: a new soldier's first
     *  scan of ~69 unknown tiles put 69% of first turns over the limit, lc25ad 9%) */
    static void bbSet(int x, int y, int old, int v) {
        int oc = old & 7, c = v & 7;
        if (oc == c) return;
        long bit = 1L << x;
        // bbBad starts all ones (unknown is bad), so unknown, wall and ruin clear and set it like enemy paint
        if (oc == ALLY_S) { bbS[y] &= ~bit; bbK[y] &= ~bit; bbC[y] &= ~bit; }
        else if (oc == ALLY_P) bbP[y] &= ~bit;
        else if (oc == ENEMY) { bbE[y] &= ~bit; bbBad[y] &= ~bit; }
        else if (oc != EMPTY) bbBad[y] &= ~bit;
        if (c == ALLY_S) bbS[y] |= bit;
        else if (c == ALLY_P) bbP[y] |= bit;
        else if (c == ENEMY) { bbE[y] |= bit; bbBad[y] |= bit; }
        else if (c != EMPTY) bbBad[y] |= bit;
        if (c == WALL || c == RUIN) {
            bbWall[y] |= bit;
            if (c == RUIN) bbR[y] |= bit;
            wallVer++;
        }
    }

    // v1.13 expansion: which 5x5 cells some unit of ours has seen (its center tile known), shared through
    // towers. Cell c = cy * CW + cx is bit c % 24 of word c / 24 (a message carries one word).
    static int CW, CH, NC, NW;
    static int[] cellSeen = new int[6], cellSent = new int[6];
    static int[] cellCast = new int[6];   // lc25el: towers: what they have broadcast of it
    static int[] cellMine = new int[6];   // lc25el: seen by me and not told to any tower yet
    static int[] cellAt = new int[6];     // lc25el: round the word last grew
    static int[] cellSkip;            // this unit: cell -> round until it does not scout it again (could not get there)

    static void init() throws GameActionException {
        // lc25eh health: new int[W*H] cost W*H bytecodes (3600 on a 60x60 map); String.repeat and toCharArray are
        // java.lang calls the engine does not instrument (one bytecode each)
        tile = "\0".repeat(G.W * G.H).toCharArray();
        int hh = G.H;
        long all = G.W >= 64 ? -1L : (1L << G.W) - 1;
        bbBad = new long[hh]; bbE = new long[hh]; bbS = new long[hh]; bbP = new long[hh]; bbWall = new long[hh]; bbC = new long[hh]; bbK = new long[hh]; bbR = new long[hh];
        for (int y = hh; --y >= 0; ) bbBad[y] = all;
        CW = (G.W + 4) / 5;
        CH = (G.H + 4) / 5;
        NC = CW * CH;
        NW = (NC + 23) / 24;
        // the engine uses these fixed constants for every map (GameWorld.patternArray)
        PAT_PAINT = GameConstants.PAINT_TOWER_PATTERN;
        PAT_MONEY = GameConstants.MONEY_TOWER_PATTERN;
        PAT_DEF = GameConstants.DEFENSE_TOWER_PATTERN;
        PAT_SRP = GameConstants.RESOURCE_PATTERN;
        if (G.BIG) Scout.init();   // lc25el
    }
    /** v1.13 economy: the resource pattern tiles the plane with period 4; a centre on x%4==2, y%4==2 needs tile (x, y)
     *  to be secondary exactly when bit ((x+2)&3)*4 + ((y+2)&3) of LAT is 1. GameConstants.RESOURCE_PATTERN (28873275)
     *  folded onto one 4x4 cell, written out so that a new unit's first turn does not build it (v1.13c) */
    static final int LAT = 20033;

    static int code(int x, int y) {
        return tile[y * G.W + x] & 7;
    }

    static void setCode(MapLocation l, int c) {
        setCode(l.x, l.y, c);
    }

    static void setCode(int x, int y, int c) {
        int i = y * G.W + x, old = tile[i];
        tile[i] = (char) ((c == ALLY_S ? old & ~7 : old & ~15) | c);
        bbSet(x, y, old, c);
    }

    static final int[] CO = {EMPTY, ALLY_P, ALLY_S, ENEMY, ENEMY};   // by PaintType.ordinal()
    static final int[] HW20 = {2, 3, 4, 4, 4, 4, 4, 3, 2}, HW8 = {2, 2, 2, 2, 2};   // half-widths of the discs r2 20 and 8
    static int scanRound = -1, scanR2;

    /** read every tile in sight (r2 < 0) or within r2 8; note ruins, symmetry, our patterns' centres.
     *  lc25el: the engine lists the tiles column by column (x, then y, both rising), so a tile's place follows from its
     *  index, and a tile that has not changed costs about 32 bytecodes (before: 85-90 for each of the 69: 6200 of a
     *  soldier's 17500, so every other turn read r2 8 only). Our marks are read on our secondary paint only: they stand on
     *  the centres of resource patterns. */
    static void scan(int r2) throws GameActionException {
        scanRound = G.round;
        boolean all = r2 < 0;
        scanR2 = all ? 20 : 8;
        MapInfo[] in = all ? G.rc.senseNearbyMapInfos() : G.rc.senseNearbyMapInfos(8);
        int w = G.W, hh = G.H, hx = G.here.x, hy = G.here.y, R = all ? 4 : 2, k = in.length;
        int[] co = CO, hw = all ? HW20 : HW8;
        char[] t = tile;
        PaintType sec = PaintType.ALLY_SECONDARY;
        boolean fresh = G.round <= G.spawnRound + 1;   // lc25eh health: no symmetry checks on the first two turns
        int x0 = hx < R ? 0 : hx - R;
        for (int x = hx + R < w ? hx + R : w - 1; x >= x0; x--) {
            int q = hw[x - hx + R], y = hy + q, y0 = hy - q;
            if (y >= hh) y = hh - 1;
            if (y0 < 0) y0 = 0;
            for (int i = y * w + x; y >= y0; y--, i -= w) {
                int c = co[in[--k].getPaint().ordinal()], old = t[i];
                if ((old & 7) == c) {
                    if (c != ALLY_S) continue;
                    if (in[k].getMark() == sec) centre(x, y, i, in[k].isResourcePatternCenter());
                    else if ((old & 8) != 0) { t[i] = (char) (old & ~8); bbK[y] &= ~(1L << x); bbC[y] &= ~(1L << x); }
                    continue;
                }
                int oc = old & 7;
                if (oc == WALL || oc == RUIN) continue;
                if (oc != UNK) {
                    t[i] = (char) ((old & ~15) | c);
                    bbSet(x, y, old, c);
                } else {
                    long bit = 1L << x;
                    MapInfo mi = in[k];
                    if (mi.isWall()) {
                        c = WALL;
                        bbWall[y] |= bit;
                        wallVer++;
                    } else if (mi.hasRuin()) {
                        c = RUIN;
                        bbWall[y] |= bit;
                        bbR[y] |= bit;
                        wallVer++;
                    } else if (c == EMPTY) bbBad[y] &= ~bit;
                    else if (c == ALLY_P) { bbP[y] |= bit; bbBad[y] &= ~bit; }
                    else if (c == ALLY_S) { bbS[y] |= bit; bbBad[y] &= ~bit; }
                    else bbE[y] |= bit;
                    t[i] = (char) (old | c);
                    if (c != RUIN && (old >> 5) != 0) blockedUntil[(old >> 5) - 1] = Integer.MAX_VALUE;   // v1.12: a mirror that is no ruin
                    if (!fresh) newTile(x, y, c);
                    else if (c == RUIN) slotOf(new MapLocation(x, y));
                }
                if (c == ALLY_S && in[k].getMark() == sec) centre(x, y, i, in[k].isResourcePatternCenter());
            }
        }
        nearest();
    }

    static void centre(int x, int y, int i, boolean active) {
        tile[i] |= 8;
        long bit = 1L << x;
        bbK[y] |= bit;
        if (active) bbC[y] |= bit;
        else bbC[y] &= ~bit;
    }

    static int nearX, nearY;   // where nearest() was last asked from
    static final int[] VIS = {124, 254, 511, 511, 511, 511, 511, 254, 124};   // rows -4 .. 4 of the disc r2 20, bit dx + 4

    /** the nearest enemy paint and empty tile (not my own) within r2 20 by memory, none in a known enemy tower's range (the
     *  pathing stops at its edge), and how many of each there are; from the bit rows, about 500 bytecodes */
    static void nearest() {
        int hx = G.here.x, hy = G.here.y, sh = hx - 4, ne = 0, nm = 0, be = 99, bm = 99, ex = 0, ey = 0, mx = 0, my = 0;
        nearX = hx;
        nearY = hy;
        long[] bE = bbE, bB = bbBad, bP = bbP, bS = bbS;
        long full = G.W >= 64 ? -1L : (1L << G.W) - 1;
        for (int y = hy > 4 ? hy - 4 : 0, y1 = hy + 4 < G.H ? hy + 4 : G.H - 1; y <= y1; y++) {
            long re = bE[y], rm = ~(bB[y] | bP[y] | bS[y]) & full;
            int v = VIS[y - hy + 4], e, m, d2 = (y - hy) * (y - hy);
            if (sh >= 0) { e = (int) (re >>> sh) & v; m = (int) (rm >>> sh) & v; }
            else { e = (int) (re << -sh) & v; m = (int) (rm << -sh) & v; }
            if ((e | m) == 0) continue;
            ne += Integer.bitCount(e);
            nm += Integer.bitCount(m);
            if (d2 == 0) m &= ~16;
            if (net > 0) { int g = ~towerRow(y, sh); e &= g; m &= g; }
            if (e != 0) {
                int a = Integer.numberOfTrailingZeros(e >>> 4), l = Integer.numberOfLeadingZeros(e & 15) - 27;   // steps right, left
                if ((e & 15) == 0 || a < l) l = -a;
                a = l * l + d2;
                if (a < be) { be = a; ex = hx - l; ey = y; }
            }
            if (m != 0) {
                int a = Integer.numberOfTrailingZeros(m >>> 4), l = Integer.numberOfLeadingZeros(m & 15) - 27;
                if ((m & 15) == 0 || a < l) l = -a;
                a = l * l + d2;
                if (a < bm) { bm = a; mx = hx - l; my = y; }
            }
        }
        nEnemyPaint = ne;
        nEmptyNear = nm;
        nearestEnemyPaint = be < 99 ? new MapLocation(ex, ey) : null;
        nearestEmpty = bm < 99 ? new MapLocation(mx, my) : null;
    }

    /** the tiles sh .. sh + 8 of row y in a known enemy tower's range */
    static int towerRow(int y, int sh) {
        int g = 0;
        for (int k = net; --k >= 0; ) {
            int dy = y - et[k].y, r = etr[k] - dy * dy;
            if (r < 0) continue;
            int q = r >= 16 ? 4 : (r >= 9 ? 3 : (r >= 4 ? 2 : (r >= 1 ? 1 : 0))), lo = et[k].x - q - sh, hi = lo + 2 * q;
            if (lo < 0) lo = 0;
            if (hi > 8) hi = 8;
            if (lo <= hi) g |= (2 << hi) - (1 << lo);
        }
        return g;
    }

    /** a tile seen for the first time: rule out symmetries it contradicts (walls and ruins only) */
    static void newTile(int x, int y, int c) {
        if (c == RUIN) slotOf(new MapLocation(x, y));
        if (sym == 1 || sym == 2 || sym == 4) return;
        int s = c == WALL ? 1 : (c == RUIN ? 2 : 0);
        int w = G.W, hh = G.H;
        if ((sym & 1) != 0) {
            int o = tile[(hh - 1 - y) * w + (w - 1 - x)] & 7;
            if (o != UNK && (o == WALL ? 1 : (o == RUIN ? 2 : 0)) != s) sym &= ~1;
        }
        if ((sym & 2) != 0) {
            int o = tile[y * w + (w - 1 - x)] & 7;
            if (o != UNK && (o == WALL ? 1 : (o == RUIN ? 2 : 0)) != s) sym &= ~2;
        }
        if ((sym & 4) != 0) {
            int o = tile[(hh - 1 - y) * w + x] & 7;
            if (o != UNK && (o == WALL ? 1 : (o == RUIN ? 2 : 0)) != s) sym &= ~4;
        }
        if (sym == 0) sym = 7; // contradiction: should not happen, start over
    }

    static int slotOf(MapLocation l) {
        int i = l.y * G.W + l.x;
        int s = tile[i] >> 5;
        if (s != 0) return s - 1;
        if (nRuin >= MAXR) return -1;
        ruin[nRuin] = l;
        tile[i] |= (nRuin + 1) << 5;
        return nRuin++;
    }

    static int slotAt(MapLocation l) {
        return (tile[l.y * G.W + l.x] >> 5) - 1;
    }

    static int typeCode(UnitType t) {
        switch (t) {
            case LEVEL_ONE_PAINT_TOWER: case LEVEL_TWO_PAINT_TOWER: case LEVEL_THREE_PAINT_TOWER: return 0;
            case LEVEL_ONE_MONEY_TOWER: case LEVEL_TWO_MONEY_TOWER: case LEVEL_THREE_MONEY_TOWER: return 1;
            default: return 2;
        }
    }

    /** newer facts win; a tower on the ruin clears the dirty flag */
    static void setRuin(int s, int ow, int tt, int paint, int rnd) {
        if (s < 0 || rnd < info[s]) return;
        int d = ow != 0 ? 0 : dirty[s];
        boolean pFlip = ow == 1 && owner[s] == 1 && ((tpaint[s] >= 120) != (paint >= 120)) && rnd - changed[s] >= 6;   // ne05
        if (owner[s] != ow || ttype[s] != tt || dirty[s] != d || info[s] == 0 || pFlip) changed[s] = rnd;
        if (owner[s] != ow) { towerVer++; stN[s] = stL[s] = 0; }
        if (ow != 0) clEnd[s] = 0;
        owner[s] = ow;
        ttype[s] = tt;
        tpaint[s] = paint;
        dirty[s] = d;
        info[s] = rnd;
    }

    static void setDirty(int s, int d, int rnd) {
        if (s < 0 || dirty[s] == d) return;
        // lc25dd: a ruin left for enemy paint is free again the moment it is seen or heard clean (an event; the block
        // was 20 rounds, DIRTY_BLOCK)
        if (d == 0 && blockDirty[s]) { blockDirty[s] = false; blockedUntil[s] = 0; }
        dirty[s] = d;
        changed[s] = rnd;
        if (rnd > info[s]) info[s] = rnd;
    }
    static boolean adjTower;   // ne05

    /** robots in vision; towers and empty ruins update the ruin table */
    static void senseUnits() throws GameActionException {
        RobotInfo[] all = G.rc.senseNearbyRobots();
        robots = all;
        int na = 0, ne = 0, bestU = 9999, bestT = 9999;
        boolean adj = false;   // ne05
        RobotInfo u = null, tw = null;
        MapLocation h = G.here;
        int rnd = G.round;
        for (int k = all.length; --k >= 0; ) {
            RobotInfo r = all[k];
            UnitType ty = r.type;
            if (ty.isTowerType()) {
                int s = slotOf(r.location);
                boolean mine = r.team == G.me;
                setRuin(s, mine ? 1 : 2, typeCode(ty), r.paintAmount, rnd);
                if (s >= 0) tpAt[s] = rnd;
                if (mine) {   // ne05
                    if (h.distanceSquaredTo(r.location) <= 8) adj = true;
                    if (s >= 0) {
                        if (ty.level > 1 && ty != UnitType.LEVEL_TWO_MONEY_TOWER) noRb[s] = Integer.MAX_VALUE;
                        else if (noRb[s] == Integer.MAX_VALUE) noRb[s] = 0;
                    }
                }
                if (!mine) {
                    int d = h.distanceSquaredTo(r.location);
                    if (d < bestT) { bestT = d; tw = r; }
                }
            } else if (r.team == G.me) {
                na++;
            } else {
                ne++;
                int d = h.distanceSquaredTo(r.location);
                if (d < bestU) { bestU = d; u = r; }
            }
        }
        adjTower = adj;   // ne05
        nAllyUnits = na;
        nEnemyUnits = ne;
        nearestEnemyUnit = u;
        nearestEnemyTower = tw;
        // ruins in vision without a tower
        MapLocation[] rs = G.rc.senseNearbyRuins(-1);
        MapLocation fr = null;
        int bestR = 9999;
        boolean read = scanRound == rnd;
        nFr = 0;
        for (int k = rs.length; --k >= 0; ) {
            MapLocation l = rs[k];
            if (G.rc.canSenseRobotAtLocation(l)) continue;   // a tower (only towers stand on ruins)
            int s = slotOf(l);
            if (s < 0 || !Pat.inside(l)) continue;
            // v1.12 towers: what I know of its 5x5 says whether it is still dirty (the flag used to clear only when
            // a mopper finished there, and nobody else went back to look)
            // lc25dd: the round is refreshed only when the dirty flag was judged this turn (all 25 tiles read), or
            // the ruin was a tower or unknown before. Refreshing it on every sight made a mopper's newer "clean"
            // report look older than the soldier's stale flag, which then went on to the towers with a fresh round
            // (defensetower (17,46): clean from r23, no soldier took it before r211)
            // lc25el: by windows of the bit rows (Pat), about 450 bytecodes a ruin in place of 750
            int x = l.x - 2, y = l.y, sw = Pat.win(bbS, x, y), pw = Pat.win(bbP, x, y), e = -1, o = 0;
            if (read) {
                int rd = Pat.RING & (scanR2 == 20 ? Pat.disc(HW20, 4, l.x - h.x, y - h.y) : Pat.disc(HW8, 2, l.x - h.x, y - h.y));
                e = Integer.bitCount(Pat.win(bbE, x, y) & rd);   // enemy tiles read this turn
                o = Integer.bitCount((sw | pw) & rd);
                if (e == 0 && rd != Pat.RING) e = -1;            // none, but some tile was not read
            }
            // lc25dp: a free ruin's type field says whether the enemy has more of its 5x5 than we have (its
            // site); it travels with the ruin messages (the field is unused for free ruins)
            if (e >= 0 || owner[s] != 0) setRuin(s, 0, e > o ? 1 : 0, 0, rnd);
            else if (info[s] <= 1) setRuin(s, 0, 0, 0, 2);   // lc25eo: part of its 5x5 seen says nothing of enemy paint; dated today it beat an earlier "dirty"
            if (e > 0) setDirty(s, 1, rnd);
            else if (e == 0) setDirty(s, 0, rnd);
            stN[s] = Integer.bitCount(sw | pw);
            stT[s] = Pat.read(sw, -1);
            stL[s] = stT[s] < 0 ? 0 : Pat.lead;   // lc25em: two tiles that tell the type = a tower going up
            if (nFr < 16) frS[nFr++] = s;
            int d = h.distanceSquaredTo(l);
            if (blockedUntil[s] <= rnd && dirty[s] == 0 && d < bestR) { bestR = d; fr = l; }
        }
        nearestFreeRuin = fr;
        if (G.type.isTowerType()) setRuin(slotOf(h), 1, typeCode(G.type), G.rc.getPaint(), rnd);
    }

    /** v1.12 towers: once the symmetry is known, a free ruin seen on one side means one at its mirror. Vision is r2 20,
     *  so soldiers painting near home never saw ruins 6-9 steps away (boxofchocolates: the champion built one of them
     *  at r48, we built our third tower at r414; on Mirage our soldiers knew 2-8 of its 22 ruins by r150). Only mirrors
     *  closer to our towers than the ruin seen; old info (round 1), so a real look wins. */
    static int nMirrored;
    static int nearOurs(MapLocation l) {
        int best = 99;
        for (int s = nRuin; --s >= 0; ) {
            if (owner[s] != 1) continue;
            int d = G.cheb(l, ruin[s]);
            if (d < best) best = d;
        }
        return best;
    }
    static void mirrorRuins() {
        if (sym != 1 && sym != 2 && sym != 4) return;
        int n = nRuin;
        if (nMirrored >= n) return;
        for (int s = nMirrored; s < n; s++) {
            if (owner[s] != 0 || info[s] == 0) continue;
            MapLocation m = mirror(ruin[s]);
            if (nearOurs(m) >= nearOurs(ruin[s])) continue;
            int t = slotOf(m);
            if (t >= 0 && info[t] == 0) setRuin(t, 0, 0, 0, 1);
        }
        nMirrored = n;
    }

    /** fm1: one half of the map is a copy of the other, so where our tower stands the enemy most likely has its own on the copy of that
     *  ruin. Taken for an enemy tower (money, dated round 1) until somebody looks or a tower tells better; a free ruin nobody has looked at for
     *  Plan.GUESS_OLD rounds counts as unknown. A few ruins a turn. */
    static MapLocation base;   // in1: a tower we started with (which side of the map is ours); goes round with the symmetry
    static int gi;
    static void guessTowers() {
        if (G.round < Plan.GUESS_FROM || nRuin == 0 || base == null || sym != 1 && sym != 2 && sym != 4) return;
        MapLocation mb = mirror(base);   // in1: only on the enemy's side of the map
        for (int k = 5; --k >= 0; ) {
            if (++gi >= nRuin) { gi = 0; if (nRuin < 5) k = 0; }
            if (owner[gi] != 1) continue;
            MapLocation m = mirror(ruin[gi]);
            if (m.distanceSquaredTo(mb) >= m.distanceSquaredTo(base)) continue;   // in1
            int t = slotOf(m);
            if (t < 0 || owner[t] != 0 || info[t] > 1 && G.round - info[t] < Plan.GUESS_OLD) continue;
            int at = info[t] > 1 ? info[t] : 1;
            setRuin(t, 2, 1, 0, at);
            sentAt[t] = changed[t];
            factCast[t] = changed[t];
        }
    }

    /** best guess of where the enemy is: mirror of loc under the first symmetry still possible */
    static MapLocation mirror(MapLocation l) {
        if ((sym & 1) != 0) return new MapLocation(G.W - 1 - l.x, G.H - 1 - l.y);
        if ((sym & 2) != 0) return new MapLocation(G.W - 1 - l.x, l.y);
        return new MapLocation(l.x, G.H - 1 - l.y);
    }

    /** nearest ally tower with at least minPaint when last seen; non-paint towers count as d*3/2+8 */
    /** v1.8 (refill module): the tower to refill at. Any of our towers gives paint (money towers too, and since
     *  rebuilds they often hold 500); cost = steps there + one step per 10 paint it is short of what I want. */
    static MapLocation towerFor(int minPaint, int want) {
        MapLocation h = G.here, best = null;
        int bd = 99999;
        boolean rich = G.rc.getMoney() >= Plan.REBUILD_CHIPS;
        for (int s = nRuin; --s >= 0; ) {
            if (owner[s] != 1) continue;
            if (Jobs.nNoWay > 0 && Jobs.isNoWay(ruin[s])) continue;   // lc25cc
            int tp = tpaint[s], extra = 0;
            // lc25dv: a money or defense tower makes no paint and spends what it has on units within a few rounds (it
            // starts with 500): its paint counts only as read off it lately. lc25dq: 55 of the 63 towers a game that
            // refill trips gave up on, on arrival, were money or defense towers holding under 30 (681 unit-turns a game
            // walking on to another tower, 12.7 units a game starving on those trips)
            if (ttype[s] != 0 && G.round - tpAt[s] > Plan.TP_STALE) tp = 0;
            // v1.9 supply: a dry tower we can rebuild gives a fresh 500 as soon as someone stands next to it
            if (tp < minPaint) {
                if (!rich || !rebuildable(s)) continue;
                tp = 500;
                extra = 2;
            }
            MapLocation r = ruin[s];
            int bonus = (ttype[s] == 1 && tp >= want ? 4 : 0) + (tp >= 300 ? 2 : 0);   // ne05
            int d = Math.max(Math.abs(r.x - h.x), Math.abs(r.y - h.y)) + extra + (tp < want ? (want - tp) / 10 : 0) - bonus;
            if (d < bd) { bd = d; best = r; }
        }
        return best;
    }

    /** lc25dq: the nearest paint tower of ours (Chebyshev), whatever paint memory says it has: it makes paint every round */
    static MapLocation nearestPaintTower() {
        MapLocation h = G.here, best = null;
        int bd = 99999;
        for (int s = nRuin; --s >= 0; ) {
            if (owner[s] != 1 || ttype[s] != 0) continue;
            if (Jobs.nNoWay > 0 && Jobs.isNoWay(ruin[s])) continue;
            MapLocation r = ruin[s];
            int d = Math.max(Math.abs(r.x - h.x), Math.abs(r.y - h.y));
            if (d < bd) { bd = d; best = r; }
        }
        return best;
    }

    /** v1.9 supply: an ally tower low enough on paint to blow itself up and rebuild (Tower.rebuild), not flagged */
    static boolean rebuildable(int s) {
        return owner[s] == 1 && noRb[s] <= G.round && tpaint[s] < (ttype[s] == 1 ? UnitType.SOLDIER.paintCost : Plan.REBUILD_PAINT);
    }


    // one pass over the ruin table per turn (ruinPass): nearest known free ruin, enemy tower, dirty ruin
    static MapLocation knownFree, knownEnemy, knownDirty, richTower;   // ne01
    static int richTowerD = 999, richTowerP;   // ne05
    static MapLocation[] et = new MapLocation[8];   // enemy towers within r2 64, for Nav
    static int[] etr = new int[8];
    static int net;

    static void ruinPass(int maxD, int[] skipClean) {
        MapLocation h = G.here;
        int hx = h.x, hy = h.y, rnd = G.round;
        int bf = maxD + 1, be = maxD + 1, bdt = maxD + 1, brt = 999, brp = 0;   // ne05
        MapLocation f = null, e = null, dt = null, rt = null;
        int n = 0;
        // lc25do contest: a mopper counts a dirty ruin on the enemy's half as Plan.THEIR_HALF_FARTHER steps farther
        // (31% of lc25dn's mopper cleaning turns were there; the enemy finished 130 of 138 such ruins anyway, while 72
        // of ours and in the middle went without a mopper)
        int[] fu = Jobs.farUntil;
        for (int s = nRuin; --s >= 0; ) {
            int ow = owner[s];
            if (info[s] == 0) continue;   // ne01
            MapLocation l = ruin[s];
            int dx = l.x - hx, dy = l.y - hy;
            if (dx < 0) dx = -dx;
            if (dy < 0) dy = -dy;
            int d = dx > dy ? dx : dy;
            if (ow == 1) {   // ne01
                int tp = tpaint[s];
                if (ttype[s] != 0 && rnd - tpAt[s] > Plan.TP_STALE) tp = 0;
                if (d < brt && tp >= (ttype[s] == 1 ? 120 : 200) && (Jobs.nNoWay == 0 || !Jobs.isNoWay(l))) {   // ne05
                    brt = d;
                    brp = tp;   // ne05
                    rt = l;
                }
                continue;
            }
            if (ow == 2) {
                if (d <= 8 && n < 8) { et[n] = l; etr[n] = ttype[s] == 2 ? 16 : 9; n++; }
                if (d < be && fu[s] <= rnd) { be = d; e = l; }
            } else {
                if (d < bf && blockedUntil[s] <= rnd && dirty[s] == 0 && (clEnd[s] <= rnd || !claimed(s, l, d))) { bf = d; f = l; }
                if (dirty[s] != 0 && (skipClean == null || skipClean[s] <= rnd && fu[s] <= rnd)) {
                    int dd = d;
                    if (skipClean != null && G.type == UnitType.MOPPER && Plan.theirHalf(l)) {
                        if (ttype[s] == 1) continue;   // lc25dp: the enemy's own site on its half
                        dd += Plan.THEIR_HALF_FARTHER;
                    }
                    if (dd < bdt) { bdt = dd; dt = l; }
                }
            }
        }
        net = n;
        knownFree = f;
        knownEnemy = e;
        knownDirty = dt;
        richTower = rt;   // ne01
        richTowerD = brt;
        richTowerP = brp;   // ne05
    }

    static final int[] CDX = {1, 1, 0, -1, -1, -1, 0, 1}, CDY = {0, 1, 1, 1, 0, -1, -1, -1};

    /** v1.13 expansion: mark my cell and its 8 neighbours as seen once their center is known (the first
     *  version looked at one neighbour a turn and 64% of the scouts' cells had already been seen by someone) */
    static void markCells() {
        int cx = G.here.x / 5, cy = G.here.y / 5;
        checkCell(cx, cy);
        for (int k = 8; --k >= 0; ) {
            int nx = cx + CDX[k], ny = cy + CDY[k];
            if (nx >= 0 && ny >= 0 && nx < CW && ny < CH) checkCell(nx, ny);
        }
    }

    static void checkCell(int cx, int cy) {
        int c = cy * CW + cx, w = c / 24, b = 1 << (c % 24);
        if ((cellSeen[w] & b) != 0) return;
        int w0 = G.W, x0 = cx * 5, y0 = cy * 5, x1 = Math.min(x0 + 4, w0 - 1), y1 = Math.min(y0 + 4, G.H - 1);
        char[] t = tile;
        // seen = its center tile is known (the first version also wanted the four corners known to the same unit;
        // units see cells piecemeal, so towers knew 11 of the 34 cells the team had seen by round 100 on headphones)
        if ((t[((y0 + y1) >> 1) * w0 + ((x0 + x1) >> 1)] & 7) == UNK) return;
        cellSeen[w] |= b;
        cellMine[w] |= b;
        cellAt[w] = G.round;
    }

    static MapLocation cellCenter(int c) {
        int cx = c % CW, cy = c / CW, x0 = cx * 5, y0 = cy * 5;
        return new MapLocation((x0 + Math.min(x0 + 4, G.W - 1)) >> 1, (y0 + Math.min(y0 + 4, G.H - 1)) >> 1);
    }

    static boolean cellIsSeen(int c) {
        return (cellSeen[c / 24] & (1 << (c % 24))) != 0;
    }

    /** v1.13 expansion: the heading (CDX/CDY index) this unit explores along. The champion's first four soldiers were
     *  17.5 steps from home at round 60 and had seen 811 tiles, ours 13 steps and 598: picking the nearest unseen point
     *  each time is a random walk around home. First heading: one of the directions that stays on my side for 6 steps
     *  from home, by id; it turns toward what it picks once twice in a row nothing unseen lies ahead. */
    static int hdg = -1, notAhead;

    static int heading() {
        if (hdg >= 0) return hdg;
        MapLocation home = G.home != null ? G.home : G.here;
        int n = 0, pick = -1;
        for (int k = 0; k < 8; k++) {
            int x = home.x + 6 * CDX[k], y = home.y + 6 * CDY[k];
            if (x < 0 || y < 0 || x >= G.W || y >= G.H || !mineSide(new MapLocation(x, y))) continue;
            n++;
        }
        int want = n > 0 ? G.id % n : 0;
        for (int k = 0; k < 8 && pick < 0; k++) {
            int x = home.x + 6 * CDX[k], y = home.y + 6 * CDY[k];
            if (n > 0 && (x < 0 || y < 0 || x >= G.W || y >= G.H || !mineSide(new MapLocation(x, y)))) continue;
            if (want-- == 0) pick = k;
        }
        hdg = pick < 0 ? (G.id & 7) : pick;
        return hdg;
    }

    /** 0 if (dx, dy) lies within 45 degrees of my heading, 6 within 90, 16 behind */
    static int offHeading(int dx, int dy) {
        int k = heading(), hx = CDX[k], hy = CDY[k];
        int dot = dx * hx + dy * hy, crs = dx * hy - dy * hx;
        if (crs < 0) crs = -crs;
        return dot > 0 ? (crs <= dot ? 0 : 6) : 16;
    }

    /** after a pick: count picks with nothing ahead; on the second one in a row turn toward the pick */
    static void turnIfNeeded(int pen, int dx, int dy) {
        if (pen == 0) { notAhead = 0; return; }
        if (++notAhead < 2) return;
        notAhead = 0;
        int best = hdg, bs = Integer.MIN_VALUE;
        for (int k = 0; k < 8; k++) {
            int s = dx * CDX[k] + dy * CDY[k];
            if (CDX[k] != 0 && CDY[k] != 0) s = s * 7 / 10;   // diagonals: unit length
            if (s > bs) { bs = s; best = k; }
        }
        hdg = best;
    }

    static boolean mineSide(MapLocation m) {
        MapLocation home = G.home != null ? G.home : G.here, mh = mirror(home);
        return m.distanceSquaredTo(home) <= m.distanceSquaredTo(mh);
    }

    /** lc25db: our free ruins already started, by type. A soldier starts on a ruin often 40-80 rounds before the tower
     *  stands (lc25da: towers 6-8 were marked with 2-5 towers standing, so the type rule saw a low count and gave money
     *  towers). lc25el: by our paint on the 5x5 as last seen, not by marks; lc25em: two tiles that tell its type. */
    static int plM, plP, plD;

    static void countPlanned(MapLocation except) {
        int m = 0, p = 0, d = 0;
        for (int s = nRuin; --s >= 0; ) {
            if (stL[s] < 2 || owner[s] != 0 || ruin[s].equals(except)) continue;
            int t = stT[s];
            if (t == 2) d++;
            else if (t == 0) p++;
            else m++;
        }
        plM = m; plP = p; plD = d;
    }

    static int countTowers(int ow, int tt) {
        int n = 0;
        for (int s = nRuin; --s >= 0; ) if (owner[s] == ow && ttype[s] == tt) n++;
        return n;
    }
}
