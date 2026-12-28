package lc25;

import battlecode.common.*;

/** World model kept by each unit: tile memory, ruins and towers, map symmetry, and what it sensed this turn.
 *  Facts only, no preferences: the queries take every threshold as an argument.
 *  tile[y*W+x] packs: bits 0-2 code, bits 3-4 our mark (1 primary, 2 secondary), bits 5+ ruin slot + 1. */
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

    static int sym = 7, symReported = 7;       // bit0 rotation, bit1 mirror x, bit2 mirror y

    static int PAT_PAINT, PAT_MONEY, PAT_DEF, PAT_SRP; // bit 5*(dx+2)+(dy+2) set = secondary color

    // sensed this turn
    static MapInfo[] near;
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
    // lc25da economy: centres of our active resource patterns this unit has seen (set when seen, cleared when a check
    // finds one gone), so a new pattern off the 4-grid never repaints tiles of an active one at a clashing offset
    static long[] bbC;
    // lc25db: our marks as bit rows (secondary / primary), kept in step with tile[] by the scan, so a pattern site is
    // checked against other patterns' marks in 5 rows (lc25da: 40 of the 48 patterns our own units broke were marked
    // over by a new pattern at a clashing offset, and passing soldiers painted the tiles to the new marks)
    static long[] bbMS, bbMP;

    /** v1.13c: only the boards whose bit changes (rewriting all six cost about 80 bytecodes a tile: a new soldier's first
     *  scan of ~69 unknown tiles put 69% of first turns over the limit, lc25ad 9%) */
    static void bbSet(int x, int y, int old, int v) {
        int oc = old & 7, c = v & 7;
        if (oc == c) return;
        long bit = 1L << x;
        // bbBad starts all ones (unknown is bad), so unknown, wall and ruin clear and set it like enemy paint
        if (oc == ALLY_S) bbS[y] &= ~bit;
        else if (oc == ALLY_P) bbP[y] &= ~bit;
        else if (oc == ENEMY) { bbE[y] &= ~bit; bbBad[y] &= ~bit; }
        else if (oc != EMPTY) bbBad[y] &= ~bit;
        if (c == ALLY_S) bbS[y] |= bit;
        else if (c == ALLY_P) bbP[y] |= bit;
        else if (c == ENEMY) { bbE[y] |= bit; bbBad[y] |= bit; }
        else if (c != EMPTY) bbBad[y] |= bit;
        if (c == WALL || c == RUIN) {
            bbWall[y] |= bit;
            wallVer++;
        }
    }

    // v1.13 expansion: which 5x5 cells some unit of ours has seen (its center tile known), shared through
    // towers. Cell c = cy * CW + cx is bit c % 24 of word c / 24 (a message carries one word).
    static int CW, CH, NC, NW;
    static int[] cellSeen = new int[6], cellSent = new int[6];
    static int[] cellSkip;            // this unit: cell -> round until it does not scout it again (could not get there)
    static int scoutC = -1, scoutSince, scoutPicked;

    static void init() throws GameActionException {
        // lc25eh health: new int[W*H] cost W*H bytecodes (3600 on a 60x60 map); String.repeat and toCharArray are
        // java.lang calls the engine does not instrument (one bytecode each)
        tile = "\0".repeat(G.W * G.H).toCharArray();
        int hh = G.H;
        long all = G.W >= 64 ? -1L : (1L << G.W) - 1;
        bbBad = new long[hh]; bbE = new long[hh]; bbS = new long[hh]; bbP = new long[hh]; bbWall = new long[hh]; bbC = new long[hh]; bbMS = new long[hh]; bbMP = new long[hh];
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
    }
    /** v1.13 economy: the resource pattern tiles the plane with period 4; a centre on x%4==2, y%4==2 needs tile (x, y)
     *  to be secondary exactly when bit ((x+2)&3)*4 + ((y+2)&3) of LAT is 1. GameConstants.RESOURCE_PATTERN (28873275)
     *  folded onto one 4x4 cell, written out so that a new unit's first turn does not build it (v1.13c) */
    static final int LAT = 20033;

    static int code(int x, int y) {
        return tile[y * G.W + x] & 7;
    }

    static int markAt(int x, int y) {
        return (tile[y * G.W + x] >> 3) & 3;
    }

    static void setCode(MapLocation l, int c) {
        int i = l.y * G.W + l.x;
        int old = tile[i];
        tile[i] = (char) ((old & ~7) | c);
        bbSet(l.x, l.y, old, tile[i]);
    }

    /** read every tile within r2 of me (whole vision when r2 < 0); note ruins, symmetry, nearest enemy paint and
     *  empty tile. A small scan keeps last turn's nearest tiles if memory says they are still empty / enemy. */
    static int scanRound = -1, scanR2;

    static void scan(int r2) throws GameActionException {
        scanRound = G.round;
        scanR2 = r2 < 0 ? GameConstants.VISION_RADIUS_SQUARED : r2;
        MapLocation oldE = nearestEnemyPaint, oldM = nearestEmpty;
        MapInfo[] infos = r2 < 0 ? G.rc.senseNearbyMapInfos() : G.rc.senseNearbyMapInfos(r2);
        near = infos;
        int w = G.W;
        char[] t = tile;
        MapLocation h = G.here;
        int ne = 0, nm = 0, bestE = 9999, bestM = 9999;
        MapLocation e = null, m = null;
        boolean first = G.round == G.spawnRound;
        boolean fresh = G.round <= G.spawnRound + 1;   // lc25eh health: no symmetry checks on the first two turns
        // lc25da: soldiers look for our pattern centres every fourth turn, and every turn while on a pattern job
        // (about 4 bytecodes a tile of our paint)
        boolean doC = !first && G.type == UnitType.SOLDIER && (Jobs.job == Plan.SRP || ((G.round + G.id) & 3) == 0);
        long[] bc = bbC;
        for (int k = infos.length; --k >= 0; ) {
            MapInfo mi = infos[k];
            MapLocation l = mi.getMapLocation();
            int i = l.y * w + l.x;
            int old = t[i];
            int oc = old & 7;
            if (oc == WALL || oc == RUIN) continue;
            int c;
            if (oc == UNK && mi.isWall()) c = WALL;
            else if (oc == UNK && mi.hasRuin()) c = RUIN;
            else {
                PaintType p = mi.getPaint();
                if (p == PaintType.EMPTY) c = EMPTY;
                else if (p == PaintType.ALLY_PRIMARY) c = ALLY_P;
                else if (p == PaintType.ALLY_SECONDARY) c = ALLY_S;
                else c = ENEMY;
            }
            if (doC && (c == ALLY_P || c == ALLY_S) && mi.isResourcePatternCenter()) bc[l.y] |= 1L << l.x;
            PaintType mk = mi.getMark();
            int mb = mk == PaintType.EMPTY ? 0 : (mk == PaintType.ALLY_SECONDARY ? 16 : 8);
            int nv = (old & ~31) | c | mb;
            if (nv != old) {
                t[i] = (char) nv;
                if (((nv ^ old) & 24) != 0) {
                    long bit = 1L << l.x;
                    int y = l.y;
                    if (mb == 16) { bbMS[y] |= bit; bbMP[y] &= ~bit; }
                    else if (mb == 8) { bbMP[y] |= bit; bbMS[y] &= ~bit; }
                    else { bbMS[y] &= ~bit; bbMP[y] &= ~bit; }
                }
                if (oc == UNK) {
                    // v1.13c: unknown before: its bbBad bit is set (init), the others clear; inline (the call cost ~55 a
                    // tile, and a new unit sees 60-70 unknown tiles, most of them our paint)
                    long bit = 1L << l.x;
                    int y = l.y;
                    if (c == EMPTY) bbBad[y] &= ~bit;
                    else if (c == ALLY_P) { bbP[y] |= bit; bbBad[y] &= ~bit; }
                    else if (c == ALLY_S) { bbS[y] |= bit; bbBad[y] &= ~bit; }
                    else if (c == ENEMY) bbE[y] |= bit;
                    else {   // wall or ruin
                        bbWall[y] |= bit;
                        wallVer++;
                    }
                } else if (oc != c) bbSet(l.x, l.y, old, nv);
            }
            if (oc == UNK) {
                if (c != RUIN && (old >> 5) != 0) blockedUntil[(old >> 5) - 1] = Integer.MAX_VALUE;   // v1.12: a mirror that is no ruin
                if (!fresh) newTile(l, c);
                else if (c == RUIN) slotOf(l);
            }
            if (c == ENEMY) {
                ne++;
                int d = h.distanceSquaredTo(l);
                // lc25ca: not one in a known enemy tower's range (the pathing stops at its edge)
                if (d < bestE && (net == 0 || !Nav.inTowerRange(l))) { bestE = d; e = l; }
            } else if (c == EMPTY) {
                nm++;
                int d = h.distanceSquaredTo(l);
                if (d < bestM && d > 0 && (net == 0 || !Nav.inTowerRange(l))) { bestM = d; m = l; }
            }
        }
        if (r2 >= 0) {
            if (e == null && oldE != null && code(oldE.x, oldE.y) == ENEMY && h.distanceSquaredTo(oldE) <= 20) e = oldE;
            if (m == null && oldM != null && code(oldM.x, oldM.y) == EMPTY && h.distanceSquaredTo(oldM) <= 20) m = oldM;
        }
        nEnemyPaint = ne;
        nEmptyNear = nm;
        nearestEnemyPaint = e;
        nearestEmpty = m;
    }

    /** a tile seen for the first time: rule out symmetries it contradicts (walls and ruins only) */
    static void newTile(MapLocation l, int c) {
        if (c == RUIN) slotOf(l);
        if (sym == 1 || sym == 2 || sym == 4) return;
        int s = c == WALL ? 1 : (c == RUIN ? 2 : 0);
        int w = G.W, hh = G.H, x = l.x, y = l.y;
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
        if (owner[s] != ow || ttype[s] != tt || dirty[s] != d || info[s] == 0) changed[s] = rnd;
        if (owner[s] != ow) towerVer++;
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

    /** v1.12 towers: enemy-painted tiles in the 5x5 around a ruin among the tiles read this turn; -1 when none but
     *  some tile was not read this turn (older memory may be stale both ways, so it neither sets nor clears) */
    static int enemyIn5(MapLocation c) {
        if (scanRound != G.round) return -1;
        int w = G.W, e = 0, u = 0, o = 0, hx = G.here.x, hy = G.here.y, r2 = scanR2;
        char[] t = tile;
        for (int dx = -2; dx <= 2; dx++) {
            int x = c.x + dx;
            if (x < 0 || x >= w) continue;
            for (int dy = -2; dy <= 2; dy++) {
                int y = c.y + dy;
                if (y < 0 || y >= G.H) continue;
                if ((x - hx) * (x - hx) + (y - hy) * (y - hy) > r2) { u++; continue; }
                int code = t[y * w + x] & 7;
                if (code == ENEMY) e++;
                else if (code == UNK) u++;
                else if (code >= ALLY_P && code != ENEMY) o++;
            }
        }
        ours5 = o;
        return e > 0 ? e : (u > 0 ? -1 : 0);
    }
    static int ours5;   // lc25dp: our tiles among those the last enemyIn5 read

    /** lc25do contest: empty tiles in the 5x5 around ruin c as I remember them */
    static int emptyIn5(MapLocation c) {
        int w = G.W, n = 0;
        char[] t = tile;
        int x0 = c.x - 2, x1 = c.x + 2, y0 = c.y - 2, y1 = c.y + 2;
        if (x0 < 0) x0 = 0;
        if (y0 < 0) y0 = 0;
        if (x1 >= w) x1 = w - 1;
        if (y1 >= G.H) y1 = G.H - 1;
        for (int y = y0; y <= y1; y++) {
            int b = y * w;
            for (int x = x0; x <= x1; x++) if ((t[b + x] & 7) == EMPTY) n++;
        }
        return n;
    }

    /** robots in vision; towers and empty ruins update the ruin table */
    static void senseUnits() throws GameActionException {
        RobotInfo[] all = G.rc.senseNearbyRobots();
        robots = all;
        int na = 0, ne = 0, bestU = 9999, bestT = 9999;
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
                if (mine && s >= 0) {
                    if (ty.level > 1 && ty != UnitType.LEVEL_TWO_MONEY_TOWER) noRb[s] = Integer.MAX_VALUE;   // v1.9 step 3b
                    else if (noRb[s] == Integer.MAX_VALUE) noRb[s] = 0;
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
        nAllyUnits = na;
        nEnemyUnits = ne;
        nearestEnemyUnit = u;
        nearestEnemyTower = tw;
        // ruins in vision without a tower
        MapLocation[] rs = G.rc.senseNearbyRuins(-1);
        MapLocation fr = null;
        int bestR = 9999;
        for (int k = rs.length; --k >= 0; ) {
            MapLocation l = rs[k];
            boolean occupied = false;
            for (int j = all.length; --j >= 0; ) {
                if (all[j].location.equals(l)) { occupied = true; break; }
            }
            if (G.type.isTowerType() && l.equals(h)) occupied = true;
            if (!occupied) {
                int s = slotOf(l);
                // v1.12 towers: what I know of its 5x5 says whether it is still dirty (the flag used to clear only when
                // a mopper finished there, and nobody else went back to look)
                // lc25dd: the round is refreshed only when the dirty flag was judged this turn (all 25 tiles read), or
                // the ruin was a tower or unknown before. Refreshing it on every sight made a mopper's newer "clean"
                // report look older than the soldier's stale flag, which then went on to the towers with a fresh round
                // (defensetower (17,46): clean from r23, no soldier took it before r211)
                if (s >= 0) {
                    int e = enemyIn5(l);
                    // lc25dp: a free ruin's type field says whether the enemy has more of its 5x5 than we have (its
                    // site); it travels with the ruin messages (the field is unused for free ruins)
                    if (e >= 0 || owner[s] != 0 || info[s] <= 1) setRuin(s, 0, e > ours5 ? 1 : 0, 0, rnd);
                    if (e > 0) setDirty(s, 1, rnd);
                    else if (e == 0) setDirty(s, 0, rnd);
                }
                int d = h.distanceSquaredTo(l);
                if (s >= 0 && blockedUntil[s] <= rnd && dirty[s] == 0 && d < bestR) { bestR = d; fr = l; }
            }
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
            int d = Math.max(Math.abs(r.x - h.x), Math.abs(r.y - h.y)) + extra + (tp < want ? (want - tp) / 10 : 0);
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
    static MapLocation knownFree, knownEnemy, knownDirty;
    static MapLocation[] et = new MapLocation[8];   // enemy towers within r2 64, for Nav
    static int[] etr = new int[8];
    static int net;

    static void ruinPass(int maxD, int[] skipClean) {
        MapLocation h = G.here;
        int hx = h.x, hy = h.y, rnd = G.round;
        int bf = maxD + 1, be = maxD + 1, bdt = maxD + 1;
        MapLocation f = null, e = null, dt = null;
        int n = 0;
        // lc25do contest: a mopper counts a dirty ruin on the enemy's half as Plan.THEIR_HALF_FARTHER steps farther
        // (31% of lc25dn's mopper cleaning turns were there; the enemy finished 130 of 138 such ruins anyway, while 72
        // of ours and in the middle went without a mopper)
        for (int s = nRuin; --s >= 0; ) {
            int ow = owner[s];
            if (ow == 1 || info[s] == 0) continue;
            MapLocation l = ruin[s];
            int dx = l.x - hx, dy = l.y - hy;
            if (dx < 0) dx = -dx;
            if (dy < 0) dy = -dy;
            int d = dx > dy ? dx : dy;
            if (ow == 2) {
                if (d <= 8 && n < 8) { et[n] = l; etr[n] = ttype[s] == 2 ? 16 : 9; n++; }
                if (d < be) { be = d; e = l; }
            } else {
                if (d < bf && blockedUntil[s] <= rnd && dirty[s] == 0) { bf = d; f = l; }
                if (dirty[s] != 0 && (skipClean == null || skipClean[s] <= rnd)) {
                    int dd = d;
                    if (skipClean != null && Plan.theirHalf(l)) {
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
    }

    static MapLocation cellCenter(int c) {
        int cx = c % CW, cy = c / CW, x0 = cx * 5, y0 = cy * 5;
        return new MapLocation((x0 + Math.min(x0 + 4, G.W - 1)) >> 1, (y0 + Math.min(y0 + 4, G.H - 1)) >> 1);
    }

    static boolean cellIsSeen(int c) {
        return (cellSeen[c / 24] & (1 << (c % 24))) != 0;
    }

    /** v1.13 expansion: the cell to look at next: of 20 random cells within 4 cells (20 steps) of mine, the nearest
     *  that no unit of ours has seen (Chebyshev steps to its center plus offHeading; cells nearer the
     *  enemy's mirror of home than my home cost 10 more); 12 random cells anywhere if none is near. ownHalf: only cells
     *  on my side. Kept 10 rounds while unseen; given up after SCOUT_MAX rounds. (A full sweep over the unseen cells
     *  cost up to 4000 bytecodes and sent 13.5% of the opening turns over the limit.) */
    static int scoutNone = -100;   // round of the last search that found no cell on my side

    static MapLocation scoutCell(boolean ownHalf) {
        int rnd = G.round;
        if (ownHalf && rnd - scoutNone < 10 && (scoutC < 0 || !mineSide(cellCenter(scoutC)))) return null;
        if (scoutC >= 0 && !cellIsSeen(scoutC)) {
            if (rnd - scoutSince > Plan.SCOUT_MAX) {
                if (cellSkip == null) cellSkip = new int[NC];
                cellSkip[scoutC] = rnd + Plan.SCOUT_SKIP;
                scoutC = -1;
            } else if (rnd - scoutPicked < 10 || Clock.getBytecodesLeft() < 6000) {
                MapLocation m = cellCenter(scoutC);
                return (!ownHalf || mineSide(m)) ? m : null;
            }
        }
        if (Clock.getBytecodesLeft() < 6000) return null;
        MapLocation h = G.here, home = G.home != null ? G.home : h, mh = mirror(home);
        int hx = h.x, hy = h.y, ax = home.x, ay = home.y, bx = mh.x, by = mh.y, id = G.id;
        int best = 1 << 30, bc = -1, cw = CW, ch = CH, gw = G.W, gh = G.H, ccx = hx / 5, ccy = hy / 5, bpen = 0, bdx = 0, bdy = 0;
        int[] skip = cellSkip, seen = cellSeen;
        for (int k = 32; --k >= 0; ) {
            int cx, cy;
            if (k >= 12) { cx = ccx + G.rand(9) - 4; cy = ccy + G.rand(9) - 4; }
            else {
                if (bc >= 0) break;
                cx = G.rand(cw); cy = G.rand(ch);
            }
            if (cx < 0 || cy < 0 || cx >= cw || cy >= ch) continue;
            int c = cy * cw + cx;
            if ((seen[c / 24] & (1 << (c % 24))) != 0 || (skip != null && skip[c] > rnd)) continue;
            int x0 = cx * 5, y0 = cy * 5;
            int x = (x0 + Math.min(x0 + 4, gw - 1)) >> 1, y = (y0 + Math.min(y0 + 4, gh - 1)) >> 1;
            int dx = x - hx, dy = y - hy;
            if (dx < 0) dx = -dx;
            if (dy < 0) dy = -dy;
            int d = dx > dy ? dx : dy;
            if ((x - ax) * (x - ax) + (y - ay) * (y - ay) > (x - bx) * (x - bx) + (y - by) * (y - by)) {
                if (ownHalf) continue;
                d += 10;
            }
            int pen = offHeading(x - hx, y - hy);
            d += pen;
            if (d < best) { best = d; bc = c; bpen = pen; bdx = x - hx; bdy = y - hy; }
        }
        if (bc >= 0) turnIfNeeded(bpen, bdx, bdy);
        if (bc < 0 && ownHalf) scoutNone = rnd;
        if (bc != scoutC) scoutSince = rnd;
        scoutC = bc;
        scoutPicked = rnd;
        return bc < 0 ? null : cellCenter(bc);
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

    /** lc25db: our free ruins already marked, by type. A soldier marks a ruin when it starts on it, often 40-80 rounds
     *  before the tower stands (lc25da: towers 6-8 were marked with 2-5 towers standing, so the type rule saw a low
     *  count and gave money towers). The mark 1 left of the ruin is secondary only for a defense tower, the one 2 left
     *  and 2 up only for a paint tower (GameConstants tower patterns). */
    static int plM, plP, plD;

    static void countPlanned(MapLocation except) {
        int m = 0, p = 0, d = 0, w = G.W, h2 = G.H - 2;
        char[] t = tile;
        for (int s = nRuin; --s >= 0; ) {
            if (owner[s] != 0) continue;
            MapLocation r = ruin[s];
            int x = r.x, y = r.y;
            if (x < 2 || y < 2 || x >= w - 2 || y >= h2 || r.equals(except)) continue;
            int mk = (t[y * w + x - 1] >> 3) & 3;
            if (mk == 0) continue;
            if (mk == 2) d++;
            else if (((t[(y - 2) * w + x - 2] >> 3) & 3) == 2) p++;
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
