#!/usr/bin/env python3
"""bank25.py TEAM BATCH... (run from the arena folder): median chip bank (TEAM line) per window for us and them, and share of rounds with >= 2000 chips"""
import sys, os, glob, collections, statistics
sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
from mech25 import dump
team = sys.argv[1]
W = [(1, 50), (51, 100), (101, 150), (151, 200), (201, 250), (251, 300)]
v = collections.defaultdict(list)
for b in sys.argv[2:]:
    for rp in sorted(glob.glob(os.path.join('out', b, '*.bc25'))):
        names = {}
        for line in open(dump(rp)):
            if line.startswith('TEAMNAME'): p = line.split(); names[p[2]] = int(p[1]); continue
            if not line.startswith('TEAM '): continue
            p = line.split(); r, t, c = int(p[1]), int(p[2]), int(p[3])
            side = 'us' if t == names.get(team) else 'them'
            for a, z in W:
                if a <= r <= z: v[(side, a)].append(c)
for a, z in W:
    u, t = v[('us', a)], v[('them', a)]
    if not u: continue
    print('r%3d-%3d  chips median us %5d them %5d   rounds with >=2000: us %4.1f%% them %4.1f%%' % (a, z, statistics.median(u), statistics.median(t),
          100.0 * sum(1 for x in u if x >= 2000) / len(u), 100.0 * sum(1 for x in t if x >= 2000) / len(t)))
