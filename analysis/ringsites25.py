#!/usr/bin/env python3
"""ringsites25.py TEAM BATCH... [--rounds 100,150,200,250] (run from the arena folder): lc25dj ring sites by the true
map: around each tower of TEAM the four pattern centres that keep its ring whole (money (+-3,+-3), paint (+-4,+-4),
defense pinwheel (3,2) (-2,3) (-3,-2) (2,-3)), and how many pass each check in turn: inside the map, 5x5 free of walls
and ruins, no enemy paint in the 5x5, no enemy paint within Chebyshev 5 (frontOk), no free ruin or enemy tower within 4,
compatible with every tower of TEAM within 4, not completed yet. Mean per game alive at that round.
(The rest of this docstring is srpsites25's.)
A site: center 2+ from the edge, its 5x5 free of walls and ruins and of enemy paint, no enemy paint within
Chebyshev 5 of the center (Soldier.frontOk), no free ruin or enemy tower within Chebyshev 4 (Soldier.srpZone; our
own towers' rings allowed), not a center TEAM already completed. Columns:
  grid   centers on x%4==2, y%4==2 (lc25ag+ rule)   any   every center   anyR  every center, ruins' zones allowed too
and for each: sites, of them 'ready' (all 25 tiles our paint in the pattern's colours), mean tiles to paint (empty or
our paint of the wrong colour), mean tiles of our paint to repaint (wrong colour)."""
import sys, glob, os, collections
sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
from mech25 import dump

args = sys.argv[1:]
ROUNDS = [100, 150, 200, 250]
if '--rounds' in args: i = args.index('--rounds'); ROUNDS = [int(v) for v in args[i + 1].split(',')]; del args[i:i + 2]
team, batches = args[0], args[1:]
RP = 28873275   # GameConstants.RESOURCE_PATTERN, bit (dx+2)*5+(dy+2) = secondary
def sec(dx, dy): return (RP >> ((dx + 2) * 5 + (dy + 2))) & 1
acc = collections.defaultdict(float); alive = collections.Counter(); games = 0
OKM = {1: [257, 0, 0, 0, 0, 0, 0, 0, 257], 2: [68, 130, 257, 0, 0, 0, 257, 130, 68], 3: [0, 68, 130, 0, 0, 0, 130, 68, 0]}
SUB = {1: [(4, 4), (4, -4), (-4, 4), (-4, -4)], 2: [(3, 3), (3, -3), (-3, 3), (-3, -3)], 3: [(3, 2), (-2, 3), (-3, -2), (2, -3)]}
STEPS = ['offered', 'in map', 'no wall/ruin', 'no enemy in 5x5', 'front ok', 'no free ruin', 'rings ok', 'not done']
for b in batches:
    for rp in sorted(glob.glob(os.path.join('out', b, '*.bc25'))):
        names = {}; rteam = {}; rtype = {}; rows = {}; W = H = 0
        ev = collections.defaultdict(list); tw = collections.defaultdict(list); first = {}; done = []
        last = 0
        for line in open(dump(rp), encoding='utf-8', errors='replace'):
            p = line.split()
            if not p: continue
            k = p[0]
            if k == 'E':
                if len(p) > 6 and p[3] == 'PAINT': ev[int(p[1])].append((int(p[2]), int(p[4]), int(p[5]), p[6]))
                elif len(p) > 5 and p[3] == 'UNPAINT': ev[int(p[1])].append((int(p[2]), int(p[4]), int(p[5]), None))
                elif len(p) > 5 and p[3] == 'XFER' and p[5] == '0': done.append((int(p[1]), int(p[2]), int(p[4])))
                continue
            if k == 'TEAMNAME': names[p[2]] = int(p[1])
            elif k == 'MAP': W, H = int(p[2]), int(p[3])
            elif k == 'ROW': rows[int(p[1])] = p[2] if len(p) > 2 else ''
            elif k == 'TYPE': rteam[int(p[1])] = int(p[2]); rtype[int(p[1])] = int(p[3])
            elif k == 'T':
                r = int(p[1]); i = int(p[2]); last = max(last, r)
                if r in ROUNDS and rtype.get(i, 9) <= 3: tw[r].append((rteam[i], int(p[3]), int(p[4]), rtype[i]))
                if r == 1: first[i] = (int(p[3]), int(p[4]))
        if team not in names: continue
        me = names[team]; games += 1
        start = {1: [], 2: []}
        for i, (x, y) in first.items():
            if rtype.get(i, 9) <= 3: start[rteam[i]].append((x, y))
        def own(x, y):
            dm = min((x - a) ** 2 + (y - c) ** 2 for a, c in start[me])
            de = min((x - a) ** 2 + (y - c) ** 2 for a, c in start[3 - me])
            return dm < de
        blocked = [False] * (W * H); ruins = []
        pm = [0] * (W * H)   # 0 empty, else (team, secondary) as team*2 + sec
        for y in range(H):
            s = rows.get(y, '')
            for x in range(W):
                c = s[x] if x < len(s) else '.'
                if c in '#R': blocked[y * W + x] = True
                if c == 'R': ruins.append((x, y))
                if c in 'aA': pm[y * W + x] = 2 + (c == 'A')
                elif c in 'bB': pm[y * W + x] = 4 + (c == 'B')
        r = 0
        for R in ROUNDS:
            if R > last: continue
            while r < R:
                r += 1
                for a, x, y, s in ev.get(r, []):
                    pm[y * W + x] = 0 if s is None else rteam.get(a, 0) * 2 + (1 if s in ('1', 'true', 'True') else 0)
            alive[R] += 1
            towers = {(x, y): t for t, x, y, ty in tw[R]}
            mine = [(x, y, ty) for t, x, y, ty in tw[R] if t == me]
            zone = [(x, y) for (x, y) in ruins if towers.get((x, y)) != me]
            ours = set((c % W, c // W) for rr, a, c in done if rr <= R and rteam.get(a) == me)
            enemy = [(j % W, j // W) for j in range(W * H) if pm[j] and pm[j] // 2 != me]
            near5 = [False] * (W * H)
            for ex, ey in enemy:
                for yy in range(max(0, ey - 5), min(H, ey + 6)):
                    base = yy * W
                    for xx in range(max(0, ex - 5), min(W, ex + 6)): near5[base + xx] = True
            seen = set()
            for tx, ty, tt in mine:
                for ox, oy in SUB.get(tt, []):
                    cx, cy = tx + ox, ty + oy
                    if (cx, cy) in seen: continue
                    seen.add((cx, cy))
                    acc[(R, 0)] += 1
                    if not (2 <= cx <= W - 3 and 2 <= cy <= H - 3): continue
                    acc[(R, 1)] += 1
                    if any(blocked[(cy + dy) * W + cx + dx] for dx in range(-2, 3) for dy in range(-2, 3)): continue
                    acc[(R, 2)] += 1
                    need = 0; bad = False
                    for dx in range(-2, 3):
                        for dy in range(-2, 3):
                            v = pm[(cy + dy) * W + cx + dx]
                            if v and v // 2 != me: bad = True
                            if v != me * 2 + sec(dx, dy): need += 1
                    if bad: continue
                    acc[(R, 3)] += 1
                    if near5[cy * W + cx]: continue
                    acc[(R, 4)] += 1
                    if any(max(abs(cx - x), abs(cy - y)) <= 4 for x, y in zone): continue
                    acc[(R, 5)] += 1
                    okr = True
                    for x2, y2, t2 in mine:
                        ox2, oy2 = cx - x2 + 4, cy - y2 + 4
                        if 0 <= ox2 <= 8 and 0 <= oy2 <= 8 and not (OKM.get(t2, [0] * 9)[oy2] >> ox2) & 1: okr = False
                    if not okr: continue
                    acc[(R, 6)] += 1
                    if (cx, cy) in ours: continue
                    acc[(R, 7)] += 1; acc[(R, 'need')] += need
print('%s: %d games; lc25dj ring sites around our towers by the true map, mean per game alive at that round' % (team, games))
for R in ROUNDS:
    g = max(alive[R], 1)
    print('r%4d (%2d games) ' % (R, alive[R]) + '  '.join('%s %.1f' % (STEPS[k], acc[(R, k)] / g) for k in range(8))
          + '  need %.1f tiles' % (acc[(R, 'need')] / max(acc[(R, 7)], 1)))
