#!/usr/bin/env python3
# open25.py (run from the arena folder) -- usage: open25.py TEAM BATCH...  Opening per side, median over games: chips at rounds 5-100 and units spawned by then
# (soldiers/splashers/moppers, cumulative).
import sys, glob, os, collections, statistics
sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
from mech25 import dump
team = sys.argv[1]; batches = sys.argv[2:]
RS = (5, 10, 15, 20, 25, 30, 40, 50, 60, 80, 100)
chips = {s: collections.defaultdict(list) for s in ('us', 'them')}
spawn = {s: collections.defaultdict(list) for s in ('us', 'them')}
for b in batches:
    for rp in sorted(glob.glob(os.path.join('out', b, '*.bc25'))):
        names = {}; ttype = {}; tteam = {}; ch = {}; sp = []
        for line in open(dump(rp), encoding='utf-8', errors='replace'):
            p = line.split()
            if not p: continue
            if p[0] == 'TEAMNAME': names[p[2]] = p[1]
            elif p[0] == 'TYPE': tteam[p[1]] = p[2]; ttype[p[1]] = p[3]
            elif p[0] == 'TEAM': ch[(int(p[1]), p[2])] = int(p[3])
            elif p[0] == 'E' and p[3] == 'SPAWN': sp.append((int(p[1]), p[5], p[6]))
        me = names[team]
        for side, t in (('us', me), ('them', '1' if me == '2' else '2')):
            for r in RS:
                if (r, t) in ch: chips[side][r].append(ch[(r, t)])
                c = collections.Counter(ty for rr, tm, ty in sp if tm == t and rr <= r)
                spawn[side][r].append((c['4'], c['5'], c['6']))
for side in ('us', 'them'):
    print(side, 'chips  ', '  '.join('r%d %d' % (r, statistics.median(chips[side][r])) for r in RS if chips[side][r]))
    print(side, 'spawned', '  '.join('r%d %s' % (r, '/'.join('%.0f' % statistics.median(v[j] for v in spawn[side][r]) for j in range(3))) for r in RS if spawn[side][r]))
