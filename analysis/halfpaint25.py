#!/usr/bin/env python3
"""halfpaint25.py TEAM BATCH... (run from the arena folder): who paints which half, and who stands there.
Halves: a tile is on TEAM's half when it is nearer (squared distance) to TEAM's nearest starting tower than to the
enemy's, on the enemy half when nearer to theirs; ties are left out. Paintable = not wall, not ruin.
At rounds 50..300 (games still running): share of each half painted by TEAM and by the enemy, and the units of each
team standing on each half (soldiers/splashers/moppers). Means over the games still running at that round."""
import sys, glob, os, collections, statistics
sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
from mech25 import dump
team = sys.argv[1]
CP = [50, 100, 150, 200, 250, 300]
acc = collections.defaultdict(list)
games = 0
for b in sys.argv[2:]:
    for rp in sorted(glob.glob(os.path.join('out', b, '*.bc25'))):
        names = {}; rteam = {}; rtype = {}; rows = {}; W = H = 0
        ev = collections.defaultdict(list); trow = collections.defaultdict(list); last = 0
        for line in open(dump(rp), encoding='utf-8', errors='replace'):
            if line.startswith('E '):
                p = line.split()
                if len(p) > 5 and p[3] in ('PAINT', 'UNPAINT'):
                    ev[int(p[1])].append((int(p[2]), p[3], int(p[4]), int(p[5])))
                continue
            p = line.split()
            if not p: continue
            k = p[0]
            if k == 'TEAMNAME': names[p[2]] = int(p[1])
            elif k == 'MAP': W, H = int(p[2]), int(p[3])
            elif k == 'ROW': rows[int(p[1])] = p[2] if len(p) > 2 else ''
            elif k == 'TYPE': rteam[int(p[1])] = int(p[2]); rtype[int(p[1])] = int(p[3])
            elif k == 'T':
                r = int(p[1]); last = max(last, r)
                if r in CP or r == 1: trow[r].append((int(p[2]), int(p[3]), int(p[4])))
        if team not in names: continue
        me = names[team]; games += 1
        start = {1: [], 2: []}
        for i, x, y in trow[1]:
            if rtype.get(i, 9) <= 3: start[rteam[i]].append((x, y))
        def half(x, y):
            dm = min((x - a) ** 2 + (y - c) ** 2 for a, c in start[me])
            de = min((x - a) ** 2 + (y - c) ** 2 for a, c in start[3 - me])
            return 'own' if dm < de else ('enemy' if de < dm else None)
        pm = [0] * (W * H); hv = [None] * (W * H); size = collections.Counter()
        for y in range(H):
            s = rows.get(y, '')
            for x in range(W):
                c = s[x] if x < len(s) else '.'
                if c in '#R': continue
                h = half(x, y); hv[y * W + x] = h
                if h: size[h] += 1
                pm[y * W + x] = 1 if c in 'aA' else (2 if c in 'bB' else 0)
        cnt = collections.Counter()
        for y in range(H):
            for x in range(W):
                h = hv[y * W + x]
                if h and pm[y * W + x]: cnt[(h, pm[y * W + x])] += 1
        for r in range(1, last):
            for a, kind, x, y in ev.get(r, []):
                j = y * W + x; h = hv[j]
                old = pm[j]; new = rteam.get(a, 0) if kind == 'PAINT' else 0
                if h and old != new:
                    if old: cnt[(h, old)] -= 1
                    if new: cnt[(h, new)] += 1
                pm[j] = new
            if r == min(last, CP[-1]) or r == last - 1:
                tag = 'end' if r == last - 1 else None
                if tag:
                    for h in ('own', 'enemy'):
                        acc[('end', h, 'us')].append(100.0 * cnt[(h, me)] / size[h])
                        acc[('end', h, 'them')].append(100.0 * cnt[(h, 3 - me)] / size[h])
            if r in CP and r < last:
                for h in ('own', 'enemy'):
                    acc[(r, h, 'us')].append(100.0 * cnt[(h, me)] / size[h])
                    acc[(r, h, 'them')].append(100.0 * cnt[(h, 3 - me)] / size[h])
                units = collections.Counter()
                for i, x, y in trow[r]:
                    t = rtype.get(i, 0)
                    if t >= 4:
                        h = half(x, y)
                        if h: units[('us' if rteam[i] == me else 'them', h, t)] += 1
                for who in ('us', 'them'):
                    for h in ('own', 'enemy'):
                        for t in (4, 5, 6):
                            acc[(r, 'units', who, h, t)].append(units[(who, h, t)])
mean = lambda v: statistics.mean(v) if v else 0
print('%s: %d games. Paint share of each half (%% of its paintable tiles), mean over games still running.' % (team, games))
print('round games | our half: ours theirs | enemy half: ours theirs | units on our half: ours s/sp/m, theirs s/sp/m | on enemy half: ours, theirs')
n = len(acc[('end', 'own', 'us')])
if n:
    print('game end (round before the last, %d games): our half ours %.1f theirs %.1f | enemy half ours %.1f theirs %.1f' % (
        n, mean(acc[('end', 'own', 'us')]), mean(acc[('end', 'own', 'them')]), mean(acc[('end', 'enemy', 'us')]), mean(acc[('end', 'enemy', 'them')])))
for r in CP:
    n = len(acc[(r, 'own', 'us')])
    if not n: continue
    u = lambda who, h: '/'.join('%.1f' % mean(acc[(r, 'units', who, h, t)]) for t in (4, 5, 6))
    print('%5d %5d | %5.1f %5.1f | %5.1f %5.1f | %s, %s | %s, %s' % (
        r, n, mean(acc[(r, 'own', 'us')]), mean(acc[(r, 'own', 'them')]), mean(acc[(r, 'enemy', 'us')]),
        mean(acc[(r, 'enemy', 'them')]), u('us', 'own'), u('them', 'own'), u('us', 'enemy'), u('them', 'enemy')))
