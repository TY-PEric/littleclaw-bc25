#!/usr/bin/env python3
"""freeruin25.py TEAM BATCH [R0 R1] (run from the arena folder): ruins on TEAM's half that are still free at R0
(no tower), what happened to them by R1, and how much TEAM worked on them in between: soldier turns whose WHY target is
the ruin (any task), TEAM paint actions inside its 5x5, the distance (Chebyshev) to TEAM's nearest tower at R0, and
whether enemy paint was in the 5x5 at R0. Means per ruin, grouped by state at R0."""
import sys, glob, os, collections, statistics, re
sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
from mech25 import dump
team, batch = sys.argv[1], sys.argv[2]
R0, R1 = (int(sys.argv[3]), int(sys.argv[4])) if len(sys.argv) > 4 else (100, 200)
rows = collections.defaultdict(list)
for rp in sorted(glob.glob(os.path.join('out', batch, '*.bc25'))):
    names = {}; rteam = {}; rtype = {}; start = {1: [], 2: []}; ruins = []; grid = {}; towerAt = {}; pos = {}
    snap = None; turns = collections.Counter(); paints = collections.Counter(); seen0 = False
    for line in open(dump(rp), encoding='utf-8', errors='replace'):
        p = line.split()
        if not p: continue
        k = p[0]
        if k == 'TEAMNAME': names[p[2]] = int(p[1]); continue
        if k == 'ROW':
            y = int(p[1]); row = p[2] if len(p) > 2 else ''
            for x, ch in enumerate(row):
                if ch == 'R': ruins.append((x, y))
                elif ch in 'aA': grid[(x, y)] = 1
                elif ch in 'bB': grid[(x, y)] = 2
            continue
        if k == 'TYPE': rteam[int(p[1])] = int(p[2]); rtype[int(p[1])] = int(p[3]); continue
        if k not in ('T', 'E'): continue
        r = int(p[1]); me = names.get(team)
        if r > R1: break
        if snap is None and r >= R0 and start[me]:
            def mine(x, y):
                return min((x - a) ** 2 + (y - b) ** 2 for a, b in start[me]) < min((x - a) ** 2 + (y - b) ** 2 for a, b in start[3 - me])
            snap = {}
            ours = [l for l, t in towerAt.items() if t == me]
            for (x, y) in ruins:
                if not mine(x, y) or (x, y) in towerAt: continue
                ps = [grid.get((x + dx, y + dy)) for dx in range(-2, 3) for dy in range(-2, 3) if dx or dy]
                st = 'enemy paint' if any(q == 3 - me for q in ps) else ('our paint' if any(q == me for q in ps) else 'clean')
                dT = min([max(abs(x - a), abs(y - b)) for a, b in ours] or [99])
                snap[(x, y)] = (st, dT)
        if k == 'T':
            i = int(p[2])
            if rtype.get(i, 9) <= 3:
                loc = (int(p[3]), int(p[4]))
                if r == 1 and loc not in pos.values(): start[rteam[i]].append(loc)
                pos[i] = loc; towerAt[loc] = rteam[i]
        elif len(p) > 4:
            if p[3] == 'PAINT':
                x, y = int(p[4]), int(p[5]); grid[(x, y)] = rteam.get(int(p[2]), 0)
                if snap is not None and rteam.get(int(p[2])) == me:
                    for (rx, ry) in snap:
                        if abs(rx - x) <= 2 and abs(ry - y) <= 2: paints[(rx, ry)] += 1
            elif p[3] == 'UNPAINT': grid.pop((int(p[4]), int(p[5])), None)
            elif p[3] == 'DIE':
                i = int(p[4])
                if i in pos and rtype.get(i, 9) <= 3: towerAt.pop(pos[i], None)
            elif p[3] == 'IND' and snap is not None and rteam.get(int(p[2])) == me and rtype.get(int(p[2])) == 4:
                m = re.match(r'E \d+ \d+ IND [A-Z]+\|(\w+)\|(\d+),(\d+)\|', line)
                if m:
                    t = (int(m.group(2)), int(m.group(3)))
                    if t in snap: turns[(t, m.group(1))] += 1
    if snap is None: continue
    for l, (st, dT) in snap.items():
        tw = towerAt.get(l)
        end = 'ours' if tw == names[team] else ('theirs' if tw is not None else 'still free')
        tot = sum(v for (t, task), v in turns.items() if t == l)
        twr = turns[(l, 'tower')]
        rows[st].append((end, tot, twr, paints[l], dT))
print('%s %s: free ruins on our half at r%d, by state then; outcome at r%d' % (team, batch, R0, R1))
for st in ('clean', 'our paint', 'enemy paint'):
    v = rows.get(st, [])
    if not v: continue
    ends = collections.Counter(a[0] for a in v)
    zero = sum(1 for a in v if a[1] == 0)
    print('  %-11s n %3d | at r%d: ours %3d theirs %3d still free %3d | soldier turns aimed at it %.0f (tower job %.0f), none at all %d | our paint actions in 5x5 %.0f | to our nearest tower %.1f'
          % (st, len(v), R1, ends['ours'], ends['theirs'], ends['still free'], statistics.mean(a[1] for a in v), statistics.mean(a[2] for a in v), zero,
             statistics.mean(a[3] for a in v), statistics.mean(a[4] for a in v)))
    for end in ('ours', 'theirs', 'still free'):
        w = [a for a in v if a[0] == end]
        if w: print('      %-10s n %3d  turns %.0f  tower-job turns %.0f  paint %.0f  dist %.1f' % (end, len(w), statistics.mean(a[1] for a in w), statistics.mean(a[2] for a in w), statistics.mean(a[3] for a in w), statistics.mean(a[4] for a in w)))
