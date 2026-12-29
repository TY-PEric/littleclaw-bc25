#!/usr/bin/env python3
"""towerlead25.py TEAM [R=150] BATCH... (run from the arena folder): per game, our and their towers alive, active patterns and coverage at round R (default 150),
and the winner; then win rate by tower difference and by coverage difference at R"""
import sys, glob, os, collections
sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
from mech25 import dump
team = sys.argv[1]; R = 150
args = sys.argv[2:]
if args and args[0].startswith('R='): R = int(args[0][2:]); args = args[1:]
rows = []
for b in args:
    for rp in sorted(glob.glob(os.path.join('out', b, '*.bc25'))):
        names = {}; rteam = {}; rtype = {}; tw = collections.Counter(); cov = {}; srp = {}; end = None; last = 0
        for line in open(dump(rp)):
            p = line.split()
            if not p: continue
            k = p[0]
            if k == 'TEAMNAME': names[p[2]] = int(p[1])
            elif k == 'TYPE': rteam[int(p[1])] = int(p[2]); rtype[int(p[1])] = int(p[3])
            elif k == 'T':
                r = int(p[1]); last = max(last, r)
                if r == R and rtype.get(int(p[2]), 9) <= 3: tw[rteam[int(p[2])]] += 1
            elif k == 'TEAM' and int(p[1]) == R:
                cov[int(p[2])] = int(p[4]) / 10.0; srp[int(p[2])] = int(p[5])
            elif k == 'END': end = int(p[1])
        if last < R or end is None: continue
        me = names.get(team); op = 3 - me
        rows.append((tw[me] - tw[op], cov.get(me, 0) - cov.get(op, 0), srp.get(me, 0) - srp.get(op, 0), end == me, tw[me], tw[op]))
print('games alive at r%d: %d, won %d' % (R, len(rows), sum(r[3] for r in rows)))
def table(idx, name, bins):
    print('win rate by %s at r%d:' % (name, R))
    for lo, hi in bins:
        g = [r for r in rows if lo <= r[idx] < hi]
        lab = ('<= %d' % (hi - 1)) if lo <= -99 else (('>= %d' % lo) if hi >= 99 else ('%d..%d' % (lo, hi - 1)))
        if g: print('   %-9s  games %3d  won %3d  (%3.0f%%)' % (lab, len(g), sum(r[3] for r in g), 100.0 * sum(r[3] for r in g) / len(g)))
table(0, 'tower difference (us - them)', [(-99, -3), (-3, -1), (-1, 1), (1, 3), (3, 99)])
table(1, 'coverage difference (points)', [(-99, -10), (-10, -3), (-3, 3), (3, 10), (10, 99)])
table(2, 'active pattern difference', [(-99, -2), (-2, 0), (0, 1), (1, 3), (3, 99)])
import statistics
print('mean towers us %.1f them %.1f' % (statistics.mean(r[4] for r in rows), statistics.mean(r[5] for r in rows)))
