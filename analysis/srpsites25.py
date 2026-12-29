#!/usr/bin/env python3
"""srpsites25.py TEAM BATCH... [--rounds 100,150,200,250] (run from the arena folder): how many resource pattern sites
TEAM had on its own half at those rounds, by the true map (not a unit's memory), mean per game alive then.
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
                if r in ROUNDS and rtype.get(i, 9) <= 3: tw[r].append((rteam[i], int(p[3]), int(p[4])))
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
            towers = {(x, y): t for t, x, y in tw[R]}
            zone = [(x, y) for (x, y) in ruins if towers.get((x, y)) != me]
            ours = set((c % W, c // W) for rr, a, c in done if rr <= R and rteam.get(a) == me)
            enemy = [(j % W, j // W) for j in range(W * H) if pm[j] and pm[j] // 2 != me]
            # enemy paint within Chebyshev 5: mark a dilated grid
            near5 = [False] * (W * H)
            for ex, ey in enemy:
                for yy in range(max(0, ey - 5), min(H, ey + 6)):
                    base = yy * W
                    for xx in range(max(0, ex - 5), min(W, ex + 6)): near5[base + xx] = True
            for cy in range(2, H - 2):
                for cx in range(2, W - 2):
                    if not own(cx, cy) or near5[cy * W + cx] or (cx, cy) in ours: continue
                    ok = True; need = 0; rep = 0
                    for dx in range(-2, 3):
                        for dy in range(-2, 3):
                            j = (cy + dy) * W + cx + dx
                            if blocked[j]: ok = False; break
                            v = pm[j]
                            want = me * 2 + sec(dx, dy)
                            if v != want:
                                need += 1
                                if v and v // 2 == me: rep += 1
                        if not ok: break
                    if not ok: continue
                    inzone = any(max(abs(cx - x), abs(cy - y)) <= 4 for x, y in zone)
                    grid = cx % 4 == 2 and cy % 4 == 2
                    for col, cond in (('grid', grid and not inzone), ('any', not inzone), ('anyR', True)):
                        if not cond: continue
                        acc[(R, col, 'n')] += 1; acc[(R, col, 'need')] += need; acc[(R, col, 'rep')] += rep
                        if need == 0: acc[(R, col, 'ready')] += 1
                        if need <= 5: acc[(R, col, 'le5')] += 1
print('%s: %d games; resource pattern sites on our half by the true map, mean per game alive at that round' % (team, games))
for R in ROUNDS:
    g = max(alive[R], 1)
    s = 'r%4d (%2d games)' % (R, alive[R])
    for col in ('grid', 'any', 'anyR'):
        n = acc[(R, col, 'n')]
        s += ' | %-4s %6.1f ready %5.1f <=5 %5.1f need %4.1f repaint %4.1f' % (col, n / g, acc[(R, col, 'ready')] / g,
             acc[(R, col, 'le5')] / g, acc[(R, col, 'need')] / max(n, 1), acc[(R, col, 'rep')] / max(n, 1))
    print(s)
