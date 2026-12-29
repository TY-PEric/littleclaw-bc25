#!/usr/bin/env python3
"""halfflow25.py TEAM BATCH... (run from the arena folder): paint flow on TEAM's half, per 50 rounds, mean per game.
Halves as in halfpaint25.py. Rebuilds the paint map from ROW + PAINT/UNPAINT and counts each change on TEAM's half by
who made it and what it replaced: empty->ours, theirs->ours (our splashers), ours->empty (their moppers),
ours->theirs (their splashers), empty->theirs, theirs->empty (our moppers); split by the actor's unit type.
Also: enemy units that died on our half and what killed them (our tower, our unit, no paint)."""
import sys, glob, os, collections, statistics
sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
from mech25 import dump
team = sys.argv[1]
WIN = 50; LAST = 300
acc = collections.Counter(); alive = collections.Counter(); games = 0
TN = {1: 'ptower', 2: 'mtower', 3: 'dtower', 4: 'sol', 5: 'spl', 6: 'mop'}
for b in sys.argv[2:]:
    for rp in sorted(glob.glob(os.path.join('out', b, '*.bc25'))):
        names = {}; rteam = {}; rtype = {}; rows = {}; W = H = 0
        ev = collections.defaultdict(list); first = {}; pos = {}; last = 0; died = []
        for line in open(dump(rp), encoding='utf-8', errors='replace'):
            if line.startswith('E '):
                p = line.split()
                if len(p) > 5 and p[3] in ('PAINT', 'UNPAINT'):
                    ev[int(p[1])].append((int(p[2]), p[3], int(p[4]), int(p[5])))
                elif len(p) > 4 and p[3] == 'DIE':
                    died.append((int(p[1]), int(p[2]), int(p[4]), int(p[5]) if len(p) > 5 else -1))
                continue
            p = line.split()
            if not p: continue
            k = p[0]
            if k == 'TEAMNAME': names[p[2]] = int(p[1])
            elif k == 'MAP': W, H = int(p[2]), int(p[3])
            elif k == 'ROW': rows[int(p[1])] = p[2] if len(p) > 2 else ''
            elif k == 'TYPE': rteam[int(p[1])] = int(p[2]); rtype[int(p[1])] = int(p[3])
            elif k == 'T':
                r = int(p[1]); i = int(p[2]); last = max(last, r)
                pos[(r, i)] = (int(p[3]), int(p[4]))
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
        pm = [0] * (W * H); hv = [False] * (W * H)
        for y in range(H):
            s = rows.get(y, '')
            for x in range(W):
                c = s[x] if x < len(s) else '.'
                if c in '#R': continue
                hv[y * W + x] = own(x, y)
                pm[y * W + x] = 1 if c in 'aA' else (2 if c in 'bB' else 0)
        for w in range(0, LAST, WIN):
            if w < last: alive[w] += 1
        for r in range(1, min(last, LAST) + 1):
            w = (r - 1) // WIN * WIN
            for a, kind, x, y in ev.get(r, []):
                j = y * W + x
                old = pm[j]; new = rteam.get(a, 0) if kind == 'PAINT' else 0
                pm[j] = new
                if not hv[j] or old == new: continue
                o = 'empty' if old == 0 else ('ours' if old == me else 'theirs')
                n = 'empty' if new == 0 else ('ours' if new == me else 'theirs')
                who = 'we' if rteam.get(a) == me else 'they'
                acc[(w, who, o + '->' + n, TN.get(rtype.get(a), '?'))] += 1
        for r, actor, v, dt in died:
            if r > LAST or rteam.get(v) == me or rtype.get(v, 0) < 4: continue
            xy = pos.get((r, v)) or pos.get((r - 1, v))
            if not xy or not own(*xy): continue
            w = (r - 1) // WIN * WIN
            if actor == v: cause = 'self/no paint'
            elif rteam.get(actor) == me: cause = 'our ' + TN.get(rtype.get(actor), '?')
            else: cause = '?'
            acc[(w, 'enemy died', TN.get(rtype[v]), cause)] += 1
print('%s: %d games. Changes on our half per game (mean over games still running in that window).' % (team, games))
keys = sorted({k[1:] for k in acc})
for w in range(0, LAST, WIN):
    n = alive[w]
    if not n: continue
    print('--- rounds %d-%d (%d games)' % (w + 1, w + WIN, n))
    rows_ = []
    for who in ('we', 'they', 'enemy died'):
        part = sorted(((k[1], k[2]), acc[(w,) + k] / n) for k in keys if k[0] == who and acc[(w,) + k])
        if part: print('  %-10s ' % who + '  '.join('%s %s %.1f' % (a, b, v) for (a, b), v in part))
