package lc25;

import battlecode.common.*;

/** World model kept by each unit: tile memory, ruins and towers, map symmetry, and what it sensed this turn.
 *  tile[y*W+x] packs: bits 0-2 code, bits 3-4 our mark (1 primary, 2 secondary), bits 5+ ruin slot + 1. */
public class Mem {
    static final int UNK = 0, WALL = 1, RUIN = 2, EMPTY = 3, ALLY_P = 4, ENEMY = 5, ALLY_S = 6;
    static int[] tile;

    static final int MAXR = 120;
    static MapLocation[] ruin = new MapLocation[MAXR];
    static int nRuin;
    static int[] owner = new int[MAXR];        // 0 no tower, 1 ally tower, 2 enemy tower
    static int[] ttype = new int[MAXR];        // 0 paint, 1 money, 2 defense
    static int[] tpaint = new int[MAXR];       // tower paint when last seen (ally towers)
    static int[] info = new int[MAXR];         // round of the newest info about this ruin
    static int[] sentAt = new int[MAXR];       // newest info round we already reported
    static int[] blockedUntil = new int[MAXR]; // soldiers skip this ruin until then

    static int sym = 7, symReported = 7;       // bit0 rotation, bit1 mirror x, bit2 mirror y

    static int PAT_PAINT, PAT_MONEY, PAT_DEF, PAT_SRP; // bit 5*(dx+2)+(dy+2) set = secondary color

    // sensed this turn
    static MapInfo[] near;
    static RobotInfo[] robots;
    static int nAllyUnits, nEnemyUnits, nEnemyPaint, nEmptyNear;
    static RobotInfo nearestEnemyUnit, nearestEnemyTower;
    static MapLocation nearestEnemyPaint, nearestEmpty, nearestFreeRuin;

    static void init() throws GameActionException {
        tile = new int[G.W * G.H];
        // the engine uses these fixed constants for every map (GameWorld.patternArray)
        PAT_PAINT = GameConstants.PAINT_TOWER_PATTERN;
        PAT_MONEY = GameConstants.MONEY_TOWER_PATTERN;
        PAT_DEF = GameConstants.DEFENSE_TOWER_PATTERN;
        PAT_SRP = GameConstants.RESOURCE_PATTERN;
    }

    static int pat(boolean[][] p) {
        int v = 0;
        for (int i = 0; i < 5; i++)
            for (int j = 0; j < 5; j++)
                if (p[i][j]) v |= 1 << (i * 5 + j);
        return v;
    }

    static int code(int x, int y) {
        return tile[y * G.W + x] & 7;
    }

    static int markAt(int x, int y) {
        return (tile[y * G.W + x] >> 3) & 3;
    }

    static boolean isAlly(int c) {
        return c == ALLY_P || c == ALLY_S;
    }

    /** read every tile in vision; note ruins, symmetry, nearest enemy paint and empty tile */
    static void scan() throws GameActionException {
        MapInfo[] infos = G.rc.senseNearbyMapInfos();
        near = infos;
        int w = G.W;
        int[] t = tile;
        MapLocation h = G.here;
        int ne = 0, nm = 0, bestE = 9999, bestM = 9999;
        MapLocation e = null, m = null;
        boolean first = G.round == G.spawnRound;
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
            PaintType mk = mi.getMark();
            int mb = mk == PaintType.EMPTY ? 0 : (mk == PaintType.ALLY_SECONDARY ? 16 : 8);
            t[i] = (old & ~31) | c | mb;
            if (oc == UNK) {
                if (!first) newTile(l, c);
                else if (c == RUIN) slotOf(l);
            }
            if (c == ENEMY) {
                ne++;
                int d = h.distanceSquaredTo(l);
                if (d < bestE) { bestE = d; e = l; }
            } else if (c == EMPTY) {
                nm++;
                int d = h.distanceSquaredTo(l);
                if (d < bestM && d > 0) { bestM = d; m = l; }
            }
        }
        nEnemyPaint = ne;
        nEmptyNear = nm;
        nearestEnemyPaint = e;
        nearestEmpty = m;
    }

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

    static int typeCode(UnitType t) {
        switch (t) {
            case LEVEL_ONE_PAINT_TOWER: case LEVEL_TWO_PAINT_TOWER: case LEVEL_THREE_PAINT_TOWER: return 0;
            case LEVEL_ONE_MONEY_TOWER: case LEVEL_TWO_MONEY_TOWER: case LEVEL_THREE_MONEY_TOWER: return 1;
            default: return 2;
        }
    }

    static void setRuin(int s, int ow, int tt, int paint, int rnd) {
        if (s < 0 || rnd < info[s]) return;
        owner[s] = ow;
        ttype[s] = tt;
        tpaint[s] = paint;
        info[s] = rnd;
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
                setRuin(s, 0, 0, 0, rnd);
                int d = h.distanceSquaredTo(l);
                if (s >= 0 && blockedUntil[s] <= rnd && d < bestR) { bestR = d; fr = l; }
            }
        }
        nearestFreeRuin = fr;
        if (G.type.isTowerType()) setRuin(slotOf(h), 1, typeCode(G.type), G.rc.getPaint(), rnd);
    }

    /** best guess of where the enemy is: mirror of loc under the first symmetry still possible */
    static MapLocation mirror(MapLocation l) {
        if ((sym & 1) != 0) return new MapLocation(G.W - 1 - l.x, G.H - 1 - l.y);
        if ((sym & 2) != 0) return new MapLocation(G.W - 1 - l.x, l.y);
        return new MapLocation(l.x, G.H - 1 - l.y);
    }

    /** nearest ally tower with at least minPaint paint when last seen; paint towers count as closer */
    static MapLocation allyTowerFor(int minPaint) {
        MapLocation h = G.here, best = null;
        int bd = 99999;
        for (int s = nRuin; --s >= 0; ) {
            if (owner[s] != 1 || tpaint[s] < minPaint) continue;
            int d = h.distanceSquaredTo(ruin[s]);
            if (ttype[s] != 0) d = d * 3 / 2 + 8;
            if (d < bd) { bd = d; best = ruin[s]; }
        }
        return best;
    }

    static int countTowers(int ow, int tt) {
        int n = 0;
        for (int s = nRuin; --s >= 0; ) if (owner[s] == ow && ttype[s] == tt) n++;
        return n;
    }

    static int slotAt(MapLocation l) {
        return (tile[l.y * G.W + l.x] >> 5) - 1;
    }
}
