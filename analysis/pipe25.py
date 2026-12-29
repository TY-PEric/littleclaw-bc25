#!/usr/bin/env python3
# pipe25.py (run from the arena folder) -- usage: pipe25.py TEAM BATCH...  Tower pipeline per side, towers 3-8 (by order of first appearance; the 2 starting towers are 1-2): for each new tower
# tile, the round the side first MARKed or PAINTed inside its 5x5 ("start"), first PAINT, the round the tower appeared,
# paint actions of the side inside the 5x5 before it appeared, distinct painters, and the enemy-painted tiles in the 5x5
# at "start" and the most at any round before completion. Medians per tower number; us = TEAM.
import sys, glob, os, collections, statistics
sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
from mech25 import dump
team = sys.argv[1]; batches = sys.argv[2:]
agg = {s: collections.defaultdict(list) for s in ('us', 'them')}
for b in batches:
    for rp in sorted(glob.glob(os.path.join('out', b, '*.bc25'))):
        names = {}; tteam = {}; ttype = {}; W = H = 0; rows = {}
        ev = collections.defaultdict(list); first_tower = {}
        for line in open(dump(rp), encoding='utf-8', errors='replace'):
            if line.startswith('E '):
                p = line.split(maxsplit=4)
                if p[3] in ('PAINT', 'UNPAINT', 'MARK'): ev[int(p[1])].append((p[2], p[3], p[4].split()))
                continue
            p = line.split()
            if not p: continue
            if p[0] == 'TEAMNAME': names[p[2]] = p[1]
            elif p[0] == 'MAP': W, H = int(p[2]), int(p[3])
            elif p[0] == 'ROW': rows[int(p[1])] = p[2] if len(p) > 2 else ''
            elif p[0] == 'TYPE': tteam[p[1]] = p[2]; ttype[p[1]] = p[3]
            elif p[0] == 'T':
                i = p[2]
                if ttype.get(i) in ('1', '2', '3'):
                    k = (int(p[3]), int(p[4]))
                    if k not in first_tower: first_tower[k] = (int(p[1]), tteam[i])
        me = names[team]
        R = max(ev) if ev else 0
        towers = {'us': [], 'them': []}
        for k, (r, t) in sorted(first_tower.items(), key=lambda kv: kv[1][0]):
            towers['us' if t == me else 'them'].append((r, k, t))
        want = {}
        for side in towers:
            for n, (r, k, t) in enumerate(towers[side], 1):
                if 3 <= n <= 8: want[k] = (side, n, r, t)
        st = {k: {'start': None, 'p1': None, 'np': 0, 'who': set(), 'e0': None, 'emax': 0} for k in want}
        pm = [0] * (W * H)
        for y, s in rows.items():
            for x, c in enumerate(s):
                if c in 'aA': pm[y * W + x] = 1
                elif c in 'bB': pm[y * W + x] = 2
        for r in range(1, R + 1):
            for a, kind, args in ev.get(r, []):
                x, y = int(args[0]), int(args[1])
                if kind == 'PAINT': pm[y * W + x] = int(tteam.get(a, '0'))
                elif kind == 'UNPAINT': pm[y * W + x] = 0
                for k, (side, n, rt, t) in want.items():
                    if r >= rt or abs(x - k[0]) > 2 or abs(y - k[1]) > 2 or tteam.get(a) != t: continue
                    q = st[k]
                    if kind in ('PAINT', 'MARK') and q['start'] is None: q['start'] = r
                    if kind == 'PAINT':
                        if q['p1'] is None: q['p1'] = r
                        q['np'] += 1; q['who'].add(a)
            if r % 2 == 0:
                for k, (side, n, rt, t) in want.items():
                    if r >= rt: continue
                    e = 0
                    for dx in range(-2, 3):
                        for dy in range(-2, 3):
                            xx, yy = k[0] + dx, k[1] + dy
                            if 0 <= xx < W and 0 <= yy < H and pm[yy * W + xx] not in (0, int(t)): e += 1
                    q = st[k]
                    if q['start'] is not None and q['e0'] is None: q['e0'] = e
                    q['emax'] = max(q['emax'], e)
        for k, (side, n, rt, t) in want.items():
            q = st[k]
            if q['start'] is None: continue
            agg[side][n].append((q['start'], q['p1'] or rt, rt, q['np'], len(q['who']), q['e0'] or 0, q['emax']))
for side in ('us', 'them'):
    print(side)
    for n in range(3, 9):
        L = agg[side][n]
        if not L: continue
        med = lambda j: statistics.median(v[j] for v in L)
        print('  tower %d (%2d games): start r%-5.0f first paint r%-5.0f built r%-5.0f | start->built %4.0f  paint actions %4.0f  painters %3.0f  enemy tiles at start %.0f max %.0f (games with any: %d)' % (
            n, len(L), med(0), med(1), med(2), statistics.median(v[2] - v[0] for v in L), med(3), med(4), med(5), med(6), sum(1 for v in L if v[6] > 0)))
