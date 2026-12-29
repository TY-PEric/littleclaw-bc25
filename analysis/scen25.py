#!/usr/bin/env python3
"""scen25.py: scenario maps for testing movement (run from the arena folder).

  python3 tools/scen25.py maps            write maps/nv_*.map25 (needs tools/MapMaker25.class)
  python3 tools/scen25.py java PKG        write src/PKG/Scen.java: each test unit's target, by map size and home tower
  python3 tools/scen25.py list            print the maps

Every scenario is a play area, all of it painted with team A's colour (no paint upkeep for the test units, only the
engine's 1 paint a turn for each ally next to a unit, which is part of crowding), then a wall row, then a sealed strip
painted with team B's colour that holds team B's two towers out of range: the strip is just big enough that team A's
paint stays under the 70% of non-wall tiles that wins at once. (12-27 first version: a third of the floor unpainted;
moppers lost 2 paint a turn there, slowed to half speed below 5% and died in the maze before arriving.)
Team A's towers each spawn a quota of moppers on rounds 1, 2, ...; the k-th unit a tower
spawns walks to that tower's k-th target and stays there. Targets are 2 apart (12-27: next to each other, the
units that had arrived drained each other's paint, 1 a turn for each ally next to it, and late ones died there). Map size identifies the scenario inside the bot, so every
scenario has its own width x height. Generic: swap the char legend and the spawn rule and it works for another year.
"""
import os, sys, random

HERE = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))


class Scen:
    def __init__(self, name, pw, ph, rounds, what):
        self.name, self.pw, self.ph, self.rounds, self.what = name, pw, ph, rounds, what
        self.W = pw
        self.g = [['.'] * self.W for _ in range(ph)]
        self.towers = []   # (char, x, y, quota, [targets])
        self._k = None

    def strip(self):
        """rows of team B paint above the wall row: enough that team A's floor is under 69% of the non-wall tiles"""
        if self._k is None:
            a = sum(1 for row in self.g for c in row if c == '.')
            other = sum(1 for row in self.g for c in row if c not in '.#')
            k = 3
            while a / (a + other + k * self.W) >= 0.69:
                k += 1
            self._k = k
        return self._k

    @property
    def H(self):
        return self.ph + 1 + self.strip()

    def wall(self, x, y):
        if 0 <= x < self.pw and 0 <= y < self.ph:
            self.g[y][x] = '#'

    def free(self, x, y):
        if 0 <= x < self.pw and 0 <= y < self.ph:
            self.g[y][x] = '.'

    def tower(self, c, x, y, targets):
        self.g[y][x] = c
        self.towers.append((c, x, y, len(targets), targets))

    def rows(self):
        k = self.strip()
        g = [r[:] for r in self.g] + [['#'] * self.W] + [[';'] * self.W for _ in range(k)]
        ty = self.ph + 1 + k // 2 + 1
        g[ty][2] = 'p'
        g[ty][6] = 'm'
        return [''.join(g[y]) for y in range(len(g) - 1, -1, -1)]

    def check(self):
        for c, x, y, q, ts in self.towers:
            for tx, ty in ts:
                assert self.g[ty][tx] == '.', (self.name, 'target on', self.g[ty][tx], tx, ty)
        assert len({(s.W, s.H) for s in ALL}) == len(ALL), 'two scenarios share a map size'


def diag():
    s = Scen('nv_diag', 26, 22, 250, 'thick diagonal wall across the straight line (galaxy-like); go round an end')
    for x in range(5, 21):
        for k in (23, 24):
            s.wall(x, k - x)
    s.tower('P', 3, 2, [(22, 19), (20, 19), (22, 17)])
    s.tower('M', 7, 1, [(18, 19), (20, 17), (22, 15)])
    return s


def pocket():
    s = Scen('nv_pocket', 27, 24, 250, 'U-shaped pocket open toward the start; target behind its bottom')
    for x in range(7, 20):
        s.wall(x, 15)
    for y in range(7, 16):
        s.wall(7, y)
        s.wall(19, y)
    s.tower('P', 11, 2, [(13, 20), (11, 20), (15, 20)])
    s.tower('M', 15, 2, [(13, 22), (11, 22), (15, 22)])
    return s


def longwall():
    s = Scen('nv_longwall', 34, 24, 300, 'long wall from the left edge, the only gap at the far right end')
    for x in range(0, 29):
        s.wall(x, 12)
    s.tower('P', 3, 3, [(4, 20), (2, 20), (6, 20)])
    s.tower('M', 7, 3, [(4, 18), (2, 18), (6, 18)])
    return s


def corridor():
    s = Scen('nv_corridor', 36, 19, 250, 'two rooms joined by a 1-wide corridor; 3 units each way (head-on)')
    for x in range(12, 24):
        for y in range(0, 19):
            if y != 9:
                s.wall(x, y)
    s.tower('P', 3, 9, [(30, 15), (30, 3), (33, 14)])
    s.tower('M', 32, 9, [(5, 15), (5, 3), (2, 14)])
    return s


def funnel():
    s = Scen('nv_funnel', 28, 21, 250, '8 units through one 1-wide gap')
    for x in range(0, 28):
        if x != 14:
            s.wall(x, 10)
    s.tower('P', 8, 3, [(4, 17), (8, 17), (12, 17), (10, 14)])
    s.tower('M', 19, 3, [(16, 17), (20, 17), (24, 17), (18, 14)])
    return s


def spiral():
    s = Scen('nv_spiral', 31, 31, 300, 'nested square rings, gaps on alternating sides; target in the middle')
    c = 15
    for k, side in ((12, 'E'), (9, 'W'), (6, 'E'), (3, 'W')):
        for x in range(c - k, c + k + 1):
            for y in range(c - k, c + k + 1):
                if max(abs(x - c), abs(y - c)) == k:
                    s.wall(x, y)
        gx = c + k if side == 'E' else c - k
        s.free(gx, c)
    s.tower('P', 1, 1, [(15, 15), (13, 15)])
    s.tower('M', 29, 1, [(17, 15), (15, 13)])
    return s


def maze():
    s = Scen('nv_maze', 41, 41, 400, 'random maze (1-wide passages, a few loops); start and goal rooms in opposite corners')
    rnd = random.Random(25)
    for x in range(41):
        for y in range(41):
            s.wall(x, y)
    cells = {(x, y) for x in range(1, 41, 2) for y in range(1, 41, 2)}
    seen = {(1, 1)}
    st = [(1, 1)]
    s.free(1, 1)
    while st:
        x, y = st[-1]
        nb = [(x + dx, y + dy) for dx, dy in ((2, 0), (-2, 0), (0, 2), (0, -2)) if (x + dx, y + dy) in cells and (x + dx, y + dy) not in seen]
        if not nb:
            st.pop()
            continue
        nx, ny = rnd.choice(nb)
        s.free((x + nx) // 2, (y + ny) // 2)
        s.free(nx, ny)
        seen.add((nx, ny))
        st.append((nx, ny))
    for _ in range(40):   # a few loops
        x, y = rnd.randrange(1, 40), rnd.randrange(1, 40)
        if (x + y) % 2 == 1:
            s.free(x, y)
    for x in range(0, 7):
        for y in range(0, 6):
            s.free(x, y)
    for x in range(34, 41):
        for y in range(35, 41):
            s.free(x, y)
    s.tower('P', 1, 1, [(37, 36), (35, 36), (39, 36)])
    s.tower('M', 5, 1, [(37, 38), (35, 38), (39, 38)])
    return s


ALL = [diag(), pocket(), longwall(), corridor(), funnel(), spiral(), maze()]
BY_NAME = {s.name: s for s in ALL}


def write_maps():
    spec = os.path.join(HERE, 'cache', 'scen25.spec')
    with open(spec, 'w') as f:
        for s in ALL:
            s.check()
            f.write('map %s %d\n' % (s.name, s.rounds))
            for r in s.rows():
                f.write(r + '\n')
            f.write('\n')
    eng = os.path.join(HERE, 'engine', 'battlecode25-java-3.1.0.jar')
    cp = eng + os.pathsep + os.path.join(HERE, 'tools')
    os.system('java -cp "%s" MapMaker25 "%s" "%s"' % (cp, spec, os.path.join(HERE, 'maps')))


def write_java(pkg):
    out = ['package %s;' % pkg, '', 'import battlecode.common.*;', '',
           '/** generated by tools/scen25.py: the target of the k-th unit a tower spawns, by map size */',
           'public class Scen {',
           '    static MapLocation target(MapLocation home, int spawnRound) {',
           '        int k = spawnRound - 1;',
           '        switch (G.W * 100 + G.H) {']
    for s in ALL:
        out.append('            case %d:' % (s.W * 100 + s.H))
        for c, x, y, q, ts in s.towers:
            arr = ', '.join('%d, %d' % t for t in ts)
            out.append('                if (home.x == %d && home.y == %d) return pick(new int[]{%s}, k);' % (x, y, arr))
        out.append('                break;')
    out += ['        }', '        return null;', '    }', '',
            '    static int quota(MapLocation tower) {',
            '        switch (G.W * 100 + G.H) {']
    for s in ALL:
        out.append('            case %d:' % (s.W * 100 + s.H))
        for c, x, y, q, ts in s.towers:
            out.append('                if (tower.x == %d && tower.y == %d) return %d;' % (x, y, q))
        out.append('                break;')
    out += ['        }', '        return 0;', '    }', '',
            '    /** the map file keeps its own round count but the server plays 2000: the test ends here instead */',
            '    static int rounds() {',
            '        switch (G.W * 100 + G.H) {']
    for s in ALL:
        out.append('            case %d: return %d;' % (s.W * 100 + s.H, s.rounds))
    out += ['        }', '        return 300;', '    }', '',
            '    static MapLocation pick(int[] a, int k) {',
            '        int n = a.length / 2;',
            '        if (k < 0) k = 0;',
            '        k %= n;',
            '        return new MapLocation(a[2 * k], a[2 * k + 1]);',
            '    }', '}', '']
    with open(os.path.join(HERE, 'src', pkg, 'Scen.java'), 'w') as f:
        f.write('\n'.join(l for l in out if l != '') + '\n')


if __name__ == '__main__':
    if sys.argv[1] == 'maps':
        write_maps()
    elif sys.argv[1] == 'java':
        write_java(sys.argv[2])
    elif sys.argv[1] == 'list':
        for s in ALL:
            print('%-12s %dx%d rounds %d units %d: %s' % (s.name, s.W, s.H, s.rounds, sum(t[3] for t in s.towers), s.what))
            for r in s.rows():
                print('   ' + r)
