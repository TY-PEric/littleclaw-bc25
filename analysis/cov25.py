#!/usr/bin/env python3
"""cov25.py TEAM BATCH... (run from the arena folder): coverage (TEAM line, % of the map's paintable tiles... as the engine reports) for us and them
at r150/200/250/300 (median over games still running), and median game end round and winner share"""
import sys, os, glob, collections, statistics
sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
from mech25 import dump
team = sys.argv[1]
RS = [150, 200, 250, 300]
v = collections.defaultdict(list); ends = []
for b in sys.argv[2:]:
    for rp in sorted(glob.glob(os.path.join('out', b, '*.bc25'))):
        names = {}; last = 0
        for line in open(dump(rp)):
            if line.startswith('TEAMNAME'): p = line.split(); names[p[2]] = int(p[1]); continue
            if not line.startswith('TEAM '): continue
            p = line.split(); r, t, c = int(p[1]), int(p[2]), int(p[4])
            last = max(last, r)
            if r in RS: v[('us' if t == names.get(team) else 'them', r)].append(c / 10.0)
        ends.append(last)
print('game end median r%d' % statistics.median(ends))
for r in RS:
    u, t = v[('us', r)], v[('them', r)]
    if u: print('r%d (n %2d)  us %5.1f  them %5.1f' % (r, len(u), statistics.median(u), statistics.median(t)))
