#!/usr/bin/env python3
"""prod25.py TEAM BATCH... (run from the arena folder): whole-map paint changes per 50 rounds by actor type, both sides (mean per game), and per
alive unit of that type (changes per unit per 50 rounds). A change = a tile set to the actor's colour from empty or
from the other side's colour (PAINT), or an enemy tile cleared (UNPAINT by a mopper)."""
import sys, glob, os, collections
sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
from mech25 import dump
team = sys.argv[1]
WIN = 50; LAST = 300
acc = collections.Counter(); alive = collections.Counter(); ng = collections.Counter()
for b in sys.argv[2:]:
    for rp in sorted(glob.glob(os.path.join('out', b, '*.bc25'))):
        names = {}; rteam = {}; rtype = {}; grid = {}; W = H = 0; maxr = 0; y = 0
        rows = []
        for line in open(dump(rp)):
            p = line.split()
            if not p: continue
            k = p[0]
            if k == 'TEAMNAME': names[p[2]] = int(p[1])
            elif k == 'TYPE': rteam[int(p[1])] = int(p[2]); rtype[int(p[1])] = int(p[3])
            elif k == 'ROW':
                yy = int(p[1]); s = p[2] if len(p) > 2 else ''
                for x, ch in enumerate(s):
                    grid[(x, yy)] = 'a' if ch in 'aA' else ('b' if ch in 'bB' else '.')
            elif k == 'T':
                r = int(p[1]); maxr = max(maxr, r)
                if r % WIN == 25 and r <= LAST:
                    i = int(p[2]); ty = rtype.get(i, 0)
                    if ty >= 4: alive[('us' if rteam.get(i) == names.get(team) else 'them', ty, (r - 1) // WIN)] += 1
            elif k == 'E' and len(p) > 5:
                r = int(p[1])
                if r > LAST: continue
                a = int(p[2]); kind = p[3]
                if kind == 'PAINT':
                    x, yy = int(p[4]), int(p[5])
                    side = 'us' if rteam.get(a) == names.get(team) else 'them'
                    col = 'a' if rteam.get(a) == 1 else 'b'
                    old = grid.get((x, yy), '.')
                    if old != col:
                        acc[(side, rtype.get(a, 0), (r - 1) // WIN, 'over' if old != '.' else 'empty')] += 1
                    grid[(x, yy)] = col
                elif kind == 'UNPAINT':
                    x, yy = int(p[4]), int(p[5])
                    side = 'us' if rteam.get(a) == names.get(team) else 'them'
                    if grid.get((x, yy), '.') != '.': acc[(side, rtype.get(a, 0), (r - 1) // WIN, 'clear')] += 1
                    grid[(x, yy)] = '.'
        for w in range(LAST // WIN):
            if maxr >= (w + 1) * WIN: ng[w] += 1
nm = {4: 'sol', 5: 'spl', 6: 'mop'}
for side in ('us', 'them'):
    print('== %s: tiles changed per game per 50 rounds (empty->mine + theirs->mine + cleared) | per alive unit' % side)
    for w in range(LAST // WIN):
        n = ng[w]
        if not n: continue
        cells = []
        for ty in (4, 5, 6):
            t = sum(acc[(side, ty, w, c)] for c in ('empty', 'over', 'clear')) / n
            u = alive[(side, ty, w)] / n
            cells.append('%s %5.0f (%4.1f/unit, n%4.1f)' % (nm[ty], t, t / u if u else 0, u))
        print('r%3d-%3d  %s' % (w * WIN + 1, (w + 1) * WIN, '   '.join(cells)))
