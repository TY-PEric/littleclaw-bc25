#!/usr/bin/env python3
"""srpfront25.py TEAM BATCH...: for every pattern TEAM completed, Chebyshev distance from its center to the nearest
enemy paint and to the nearest enemy unit at completion, and the distance to our nearest tower, grouped by fate
(broken by enemy before/after 50 rounds, or lived 50). Distances capped at 15."""
import sys, glob, re, collections, statistics
sys.path.insert(0, '/home/user/bc25/arena/tools')
from mech25 import dump
team, batches = sys.argv[1], sys.argv[2:]
def sec(dx, dy):
    return (abs(dy) == 2 and dx != 0) or (abs(dy) == 1 and abs(dx) == 2) or (dx == 0 and dy == 0)
rows = collections.defaultdict(list)
for b in batches:
    for rp in sorted(glob.glob('/home/user/bc25/arena/out/%s/*.bc25' % b)):
        names, rteam, rtype = {}, {}, {}
        grid = {}; last = 0; pos = {}; posr = {}; dead = set()
        live = {}   # center -> (round, dE, dU, dT)
        for line in open(dump(rp)):
            p = line.split()
            if not p: continue
            k = p[0]
            if k == 'TEAMNAME': names[p[2]] = int(p[1])
            elif k == 'ROW':
                y = int(p[1]); row = p[2] if len(p) > 2 else ''
                for x, ch in enumerate(row):
                    if ch in 'aA': grid[(x, y)] = (1, ch == 'A')
                    elif ch in 'bB': grid[(x, y)] = (2, ch == 'B')
            elif k == 'TYPE': rteam[int(p[1])] = int(p[2]); rtype[int(p[1])] = int(p[3])
            elif k == 'END': last = int(p[3])
            elif k == 'T':
                i = int(p[2]); pos[i] = (int(p[3]), int(p[4])); posr[i] = int(p[1])
            elif k == 'E' and len(p) > 3:
                r, actor, kind = int(p[1]), int(p[2]), p[3]
                me = names.get(team)
                if kind == 'DIE': dead.add(int(p[4]) if len(p) > 4 and p[4].isdigit() else actor)
                if kind == 'PAINT' or kind == 'UNPAINT':
                    x, y = int(p[4]), int(p[5])
                    new = (rteam.get(actor, 0), p[6] == '1') if kind == 'PAINT' else None
                    old = grid.get((x, y))
                    if new is None: grid.pop((x, y), None)
                    else: grid[(x, y)] = new
                    if new == old: continue
                    for c, info in list(live.items()):
                        dx, dy = x - c[0], y - c[1]
                        if abs(dx) > 2 or abs(dy) > 2: continue
                        if new == (me, sec(dx, dy)): continue
                        who = 'own' if rteam.get(actor) == me else 'enemy'
                        age = r - info[0]
                        rows[(who, age < 50)].append(info[1:])
                        del live[c]
                elif kind == 'IND' and rteam.get(actor) == me:
                    m = re.search(r'srp done (\d+),(\d+)', line)
                    if m:
                        c = (int(m.group(1)), int(m.group(2)))
                        if c in live: continue
                        dE = min([max(abs(c[0] - x), abs(c[1] - y)) for (x, y), v in grid.items() if v[0] != me] or [99])
                        dU = min([max(abs(c[0] - q[0]), abs(c[1] - q[1])) for i, q in pos.items()
                                  if rteam.get(i) != me and i not in dead and r - posr[i] <= 2 and rtype.get(i, 0) >= 4] or [99])
                        dT = min([max(abs(c[0] - q[0]), abs(c[1] - q[1])) for i, q in pos.items()
                                  if rteam.get(i) == me and i not in dead and r - posr[i] <= 2 and rtype.get(i, 0) <= 3] or [99])
                        live[c] = (r, min(dE, 15), min(dU, 15), min(dT, 15))
        for c, info in live.items():
            rows[('intact', last - info[0] >= 50)].append(info[1:])
names_ = {('enemy', True): 'enemy broke it <50', ('enemy', False): 'enemy broke it >=50', ('own', True): 'own broke it <50',
          ('own', False): 'own broke it >=50', ('intact', True): 'intact, lived 50', ('intact', False): 'intact, game ended'}
for key in [('enemy', True), ('enemy', False), ('own', True), ('own', False), ('intact', True), ('intact', False)]:
    v = rows.get(key, [])
    if not v: continue
    dE = sorted(a[0] for a in v); dU = sorted(a[1] for a in v); dT = sorted(a[2] for a in v)
    hist = collections.Counter(min(a[0], 10) for a in v)
    print('%-20s n %3d | enemy paint med %4.1f  enemy unit med %4.1f  our tower med %4.1f | enemy paint dist hist %s'
          % (names_[key], len(v), statistics.median(dE), statistics.median(dU), statistics.median(dT), dict(sorted(hist.items()))))
