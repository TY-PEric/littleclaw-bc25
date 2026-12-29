#!/usr/bin/env python3
# drain25.py (run from the arena folder) -- usage: drain25.py TEAM ROUNDS BATCH...  Where TEAM's units lose paint, r1-ROUNDS: rebuild the paint map from ROW + PAINT/UNPAINT events, then for every unit
# turn (T line) take the tile it stands on (ally/empty/enemy) and the allies (units and towers) in its 8 neighbours,
# and the engine drain: ally n, empty b+n, enemy 2b+2n (b = 1, mopper 2). Split by unit type and by WHY task.
import sys, glob, os, collections
sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
from mech25 import dump
team = sys.argv[1]; R = int(sys.argv[2]); batches = sys.argv[3:]
tiles = collections.Counter(); drain = collections.Counter(); turns = collections.Counter()
bytask = collections.defaultdict(lambda: [0, 0, 0, 0])   # turns, drain, enemy-tile turns, adjacency drain
ngames = 0
for b in batches:
    for rp in sorted(glob.glob(os.path.join('out', b, '*.bc25'))):
        ngames += 1
        names = {}; tteam = {}; ttype = {}; W = H = 0; paint = None
        rows = {}; ev = collections.defaultdict(list); trow = collections.defaultdict(list); why = {}
        for line in open(dump(rp), encoding='utf-8', errors='replace'):
            if line.startswith('E '):
                p = line.split(maxsplit=4)
                r = int(p[1])
                if r > R: continue
                if p[3] == 'PAINT' or p[3] == 'UNPAINT': ev[r].append((p[2], p[3], p[4].split()))
                elif p[3] == 'IND': why[(r, p[2])] = p[4].strip().split('|')
                continue
            p = line.split()
            if not p: continue
            if p[0] == 'TEAMNAME': names[p[2]] = p[1]
            elif p[0] == 'MAP': W, H = int(p[2]), int(p[3])
            elif p[0] == 'ROW': rows[int(p[1])] = p[2] if len(p) > 2 else ''
            elif p[0] == 'TYPE': tteam[p[1]] = p[2]; ttype[p[1]] = p[3]
            elif p[0] == 'T':
                r = int(p[1])
                if r <= R: trow[r].append((p[2], int(p[3]), int(p[4]), int(p[6])))
        me = names[team]
        # paint map: 0 empty, 1 team 1, 2 team 2
        pm = [0] * (W * H)
        for y, s in rows.items():
            for x, c in enumerate(s):
                if c in 'aA': pm[y * W + x] = 1
                elif c in 'bB': pm[y * W + x] = 2
        for r in range(1, R + 1):
            for a, k, args in ev.get(r, []):
                x, y = int(args[0]), int(args[1])
                pm[y * W + x] = int(tteam.get(a, '0')) if k == 'PAINT' else 0
            occ = {}
            for i, x, y, pa in trow.get(r, []): occ[(x, y)] = tteam.get(i)
            for i, x, y, pa in trow.get(r, []):
                if tteam.get(i) != me or ttype.get(i) not in ('4', '5', '6'): continue
                n = 0
                for dx in (-1, 0, 1):
                    for dy in (-1, 0, 1):
                        if (dx or dy) and occ.get((x + dx, y + dy)) == me: n += 1
                bb = 2 if ttype[i] == '6' else 1
                v = pm[y * W + x]
                kind = 'ally' if v == int(me) else ('empty' if v == 0 else 'enemy')
                d = n if kind == 'ally' else (bb + n if kind == 'empty' else 2 * bb + 2 * n)
                t = ttype[i]
                tiles[(t, kind)] += 1; drain[(t, kind)] += d; turns[t] += 1
                w = why.get((r, i))
                task = (w[0] + ':' + w[1]) if w and len(w) > 1 else '?'
                q = bytask[(t, task)]
                q[0] += 1; q[1] += d; q[2] += kind == 'enemy'; q[3] += n if kind == 'ally' else (n if kind == 'empty' else 2 * n)
tn = {'4': 'soldier', '5': 'splasher', '6': 'mopper'}
print(team, batches, 'games', ngames, 'rounds 1 -', R)
for t in ('4', '5', '6'):
    T = turns[t]
    if not T: continue
    D = sum(drain[(t, k)] for k in ('ally', 'empty', 'enemy'))
    print('%-8s unit turns %6d  drain per turn %.2f  ' % (tn[t], T, D / T) + '  '.join('%s %4.1f%% turns %4.1f%% drain' % (k, 100 * tiles[(t, k)] / T, 100 * drain[(t, k)] / max(1, D)) for k in ('ally', 'empty', 'enemy')))
    rows_ = sorted(((v[1], k[1], v) for k, v in bytask.items() if k[0] == t), reverse=True)[:7]
    for dd, task, v in rows_:
        print('     %-22s turns %5.1f%%  drain/turn %.2f  share of drain %4.1f%%  on enemy paint %4.1f%%  from crowding %4.1f%%' % (task, 100 * v[0] / T, v[1] / max(1, v[0]), 100 * v[1] / max(1, D), 100 * v[2] / max(1, v[0]), 100 * v[3] / max(1, v[1])))
