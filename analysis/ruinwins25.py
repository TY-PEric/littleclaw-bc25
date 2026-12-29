#!/usr/bin/env python3
"""ruinwins25.py TEAM BATCH... (run from the arena folder): per map, ruins (R in the dump's ROW lines) and area; win rate of TEAM by ruin count band."""
import sys, glob, os, collections
sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
from mech25 import dump
team = sys.argv[1]; rows = []
for b in sys.argv[2:]:
    for rp in sorted(glob.glob(os.path.join('out', b, '*.bc25'))):
        names = {}; ruins = 0; w = h = 0; end = None; seen = set()
        for line in open(dump(rp)):
            p = line.split()
            if not p: continue
            if p[0] == 'TEAMNAME': names[p[2]] = int(p[1])
            elif p[0] == 'MAP': w, h = int(p[2]), int(p[3])
            elif p[0] == 'ROW' and p[1] not in seen: seen.add(p[1]); ruins += p[2].count('R')
            elif p[0] == 'END': end = int(p[1])
        if team not in names: continue
        rows.append((ruins, w * h, end == names[team], os.path.basename(rp).split('-on-')[-1][:-5]))
bands = [(0, 9), (9, 13), (13, 17), (17, 23), (23, 99)]
for lo, hi in bands:
    g = [r for r in rows if lo <= r[0] < hi]
    if g: print('ruins %2d..%-2d games %3d won %2d  mean area %4.0f  maps won: %s' % (lo, hi - 1, len(g), sum(r[2] for r in g), sum(r[1] for r in g) / len(g), ' '.join(r[3] for r in g if r[2])))
