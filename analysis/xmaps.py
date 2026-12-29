#!/usr/bin/env python3
"""xmaps.py: extreme maps, every one legal by the map rules (20-60 a side, symmetric, walls under 20%, ruins 5 apart, no wall within 2 of a ruin),
each with one thing pushed to the end of its range. They are for finding where a bot falls apart on maps nobody has seen.
  python3 tools/xmaps.py write          maps/x_*.map25 and sets/x1.txt, x2.txt (our side A / B); python3 tools/xmaps.py show NAME"""
import os, sys, random, subprocess
HERE = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))

class M:
    """one map; everything is put in twice, at (x,y) and at its image (sym: r = turned by half, v = left-right, h = up-down)"""
    def __init__(s, name, w, h, sym='r', what=''):
        s.name, s.w, s.h, s.sym, s.what = name, w, h, sym, what
        s.g = [[','] * w for _ in range(h)]
        s.ruins = []
    def img(s, x, y): return (s.w - 1 - x if s.sym in 'rv' else x, s.h - 1 - y if s.sym in 'rh' else y)
    def near(s, x, y, d=2): return any(abs(x - a) <= d and abs(y - b) <= d for a, b in s.ruins)
    def ok(s, x, y):
        """a ruin may stand here: 2 from the edge, 5 from other ruins, no wall in its 5x5, its image too"""
        if not (2 <= x < s.w - 2 and 2 <= y < s.h - 2): return False
        a, b = s.img(x, y)
        if (a, b) != (x, y) and (a - x) ** 2 + (b - y) ** 2 < 25: return False
        return all((x - p) ** 2 + (y - q) ** 2 >= 25 for p, q in s.ruins) and all(s.g[j][i] != '#' for i in range(x - 2, x + 3) for j in range(y - 2, y + 3))
    def ruin(s, x, y, c='R'):
        assert s.ok(x, y), (s.name, x, y, c)
        a, b = s.img(x, y)
        s.g[y][x] = c; s.g[b][a] = {'P': 'p', 'M': 'm'}.get(c, c); s.ruins += [(x, y), (a, b)]
    def tryruin(s, x, y):
        if s.ok(x, y) and s.img(x, y) != (x, y): s.ruin(x, y); return True
        return False
    def wall(s, x, y):
        if not (0 <= x < s.w and 0 <= y < s.h): return
        a, b = s.img(x, y)
        if s.g[y][x] == ',' and s.g[b][a] == ',' and not s.near(x, y) and not s.near(a, b): s.g[y][x] = '#'; s.g[b][a] = '#'
    def clear(s, x, y):
        a, b = s.img(x, y)
        for i, j in ((x, y), (a, b)):
            if s.g[j][i] == '#': s.g[j][i] = ','
    def walls(s): return sum(c == '#' for r in s.g for c in r)
    def rows(s): return [''.join(s.g[y]) for y in range(s.h - 1, -1, -1)]
    def reach(s):
        st = next((x, y) for y in range(s.h) for x in range(s.w) if s.g[y][x] == 'P'); seen = {st}; q = [st]
        while q:
            x, y = q.pop()
            for i, j in s.around(x, y):
                if (i, j) not in seen and s.g[j][i] != '#': seen.add((i, j)); q.append((i, j))
        return seen
    def around(s, x, y): return [(i, j) for i in range(x - 1, x + 2) for j in range(y - 1, y + 2) if (i, j) != (x, y) and 0 <= i < s.w and 0 <= j < s.h]
    def check(s):
        """opens closed-off pockets (one wall tile each), then holds the map against the rules"""
        for _ in range(200):
            seen = s.reach()
            c = [(x, y) for y in range(s.h) for x in range(s.w) if s.g[y][x] == '#' and any(q in seen for q in s.around(x, y)) and any(q not in seen and s.g[q[1]][q[0]] != '#' for q in s.around(x, y))]
            if not c: break
            s.clear(*c[len(c) // 2])
        free = sum(c != '#' for r in s.g for c in r)
        assert len(s.reach()) == free, (s.name, 'closed off', free - len(s.reach()))
        assert s.walls() * 100 < 20 * s.w * s.h, (s.name, 'walls', s.walls() / s.w / s.h)
        for y in range(s.h):
            for x in range(s.w):
                a, b = s.img(x, y); assert s.g[b][a] == {'P': 'p', 'M': 'm', 'p': 'P', 'm': 'M'}.get(s.g[y][x], s.g[y][x]), (s.name, 'not symmetric', x, y)
        return s

def make():
    L = []
    def new(*a, **k): L.append(M(*a, **k)); return L[-1]
    m = new('x_tinypoor', 20, 20, 'r', 'smallest map, two ruins'); m.ruin(3, 3, 'P'); m.ruin(9, 3, 'M'); m.ruin(3, 12)
    m = new('x_tinyrich', 20, 20, 'r', 'smallest map, ruins everywhere'); m.ruin(2, 2, 'P'); m.ruin(7, 2, 'M')
    for y in range(2, 18, 5):
        for x in range(2, 18, 5): m.tryruin(x, y)
    m = new('x_hugepoor', 60, 60, 'r', 'largest map, four ruins, all in corners'); m.ruin(20, 25, 'P'); m.ruin(26, 20, 'M'); m.ruin(3, 3); m.ruin(3, 56)
    m = new('x_hugerich', 60, 60, 'r', 'largest map, a ruin every 6 tiles'); m.ruin(8, 8, 'P'); m.ruin(14, 8, 'M')
    for y in range(2, 58, 6):
        for x in range(2, 58, 6): m.tryruin(x, y)
    m = new('x_face', 40, 40, 'r', 'the two starts stand face to face in the middle'); m.ruin(16, 16, 'P'); m.ruin(22, 14, 'M')
    for x, y in ((5, 5), (5, 20), (5, 34), (14, 34), (20, 5), (34, 5)): m.tryruin(x, y)
    m = new('x_lane', 60, 20, 'v', 'long and narrow, three lanes'); m.ruin(4, 4, 'P'); m.ruin(4, 14, 'M')
    for x in (14, 24): m.ruin(x, 3); m.ruin(x, 16)
    for x in range(9, 30): m.wall(x, 7); m.wall(x, 12)
    m = new('x_noruin', 30, 30, 'r', 'no ruin but the starting towers'); m.ruin(5, 5, 'P'); m.ruin(12, 5, 'M')
    m = new('x_center', 45, 45, 'r', 'every ruin in the middle'); m.ruin(4, 4, 'P'); m.ruin(10, 4, 'M')
    for y in range(12, 33, 5):
        for x in range(12, 33, 5): m.tryruin(x, y)
    m = new('x_corners', 50, 50, 'r', 'start in the middle, every ruin in a corner'); m.ruin(20, 20, 'P'); m.ruin(26, 18, 'M')
    for a, b in ((2, 2), (7, 2), (2, 7), (2, 47), (7, 47), (2, 42)): m.ruin(a, b)
    m = new('x_gate', 40, 40, 'v', 'a wall down the middle with two gates one tile wide'); m.ruin(6, 8, 'P'); m.ruin(6, 30, 'M')
    for x, y in ((13, 4), (13, 14), (13, 24), (13, 35), (5, 19)): m.ruin(x, y)
    for y in range(40): m.wall(19, y)
    m.clear(19, 2); m.clear(19, 37)
    m = new('x_pocket', 40, 40, 'r', 'the start sits in a walled room with one way out, one tile wide'); m.ruin(5, 5, 'P'); m.ruin(11, 5, 'M')
    for i in range(0, 17): m.wall(i, 10); m.wall(16, i if i < 11 else 10)
    m.clear(1, 10)
    for x, y in ((5, 15), (13, 15), (22, 5), (30, 5), (36, 10), (20, 13)): m.tryruin(x, y)
    m = new('x_apart', 50, 50, 'h', 'the paint and the money tower of a side stand at opposite ends'); m.ruin(3, 5, 'P'); m.ruin(46, 5, 'M')
    for x, y in ((12, 10), (24, 6), (36, 10), (24, 16), (6, 20), (43, 20)): m.ruin(x, y)
    m = new('x_diag', 45, 45, 'r', 'diagonal walls all over'); m.ruin(4, 4, 'P'); m.ruin(12, 4, 'M')
    for x, y in ((4, 14), (20, 8), (14, 20), (30, 5), (38, 10), (6, 28)): m.tryruin(x, y)
    for k in range(-40, 80, 13):
        for t in range(45):
            if t % 11 < 8: m.wall(t, t + k); m.wall(t, t + k + 1)
    m = new('x_maze', 50, 50, 'r', 'a maze: thin walls, many dead ends'); m.ruin(5, 5, 'P'); m.ruin(12, 5, 'M')
    for x, y in ((5, 15), (20, 5), (14, 20), (30, 8), (42, 5), (5, 30), (24, 14)): m.tryruin(x, y)
    rng = random.Random(5)
    for y in range(3, 25, 5):
        gap = rng.randrange(3, 47)
        for x in range(50):
            if abs(x - gap) > 1 and (x * 7 + y) % 23 > 1: m.wall(x, y)
    for x in range(6, 50, 11):
        for y in range(4, 25): m.wall(x, y) if rng.random() < .6 else None
    m = new('x_shell', 45, 45, 'r', 'every ruin behind a horseshoe wall that opens away from the start'); m.ruin(5, 5, 'P'); m.ruin(12, 5, 'M')
    for x, y in ((8, 17), (22, 9), (34, 9), (8, 33), (19, 22)):
        if not m.tryruin(x, y): continue
        for d in range(-3, 4): m.wall(x + d, y - 3); m.wall(x - 3, y + d)
    return [q.check() for q in L]

if __name__ == '__main__':
    os.chdir(HERE); L = make()
    if sys.argv[1] == 'show':
        for q in L:
            if len(sys.argv) < 3 or q.name == sys.argv[2]: print(q.name, q.w, q.h, q.what, 'walls %.0f%%, ruins %d' % (100 * q.walls() / q.w / q.h, len(q.ruins) - 4)); print('\n'.join(q.rows()) if len(sys.argv) > 2 else '')
    else:
        open('cache/xmaps.spec', 'w').write('\n'.join('map %s 2000\n%s\n' % (q.name, '\n'.join(q.rows())) for q in L))
        jar = 'engine/battlecode25-java-3.1.0.jar'
        r = subprocess.run(['java', '-cp', 'tools' + os.pathsep + jar, 'MapMaker25', 'cache/xmaps.spec', 'maps'], capture_output=True, text=True); print(r.stdout + r.stderr)
        for s, f in (('A', 'x1'), ('B', 'x2')): open('sets/%s.txt' % f, 'w').write(''.join('%s X %s\n' % (q.name, s) for q in L))
