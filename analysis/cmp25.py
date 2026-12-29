#!/usr/bin/env python3
"""cmp25.py TEAM:BATCH [TEAM:BATCH...] (run from the arena folder): one line per batch with wins, mean coverage % at
r100/150/200, mean towers alive (ours/theirs) at r100/150/200 and units alive at r150. TEAM is our package name."""
import sys, glob, os, collections, statistics
sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
from mech25 import dump
CUTS = (100, 150, 200)
for arg in sys.argv[1:]:
    team, batch = arg.split(':')
    cov = collections.defaultdict(list); tw = collections.defaultdict(list); un = collections.defaultdict(list)
    wins = n = 0
    res = os.path.join('out', batch, 'results.txt')
    for line in open(res, encoding='utf-8'):
        p = line.split()
        if len(p) < 4: continue
        n += 1
        w = p[0] if p[3] == 'A' else p[1]
        if w == team: wins += 1
    for rp in sorted(glob.glob(os.path.join('out', batch, '*.bc25'))):
        names = {}; rteam = {}; rtype = {}; alive = {}; cur = collections.Counter(); lastr = 0; got = {}
        end = 0
        for line in open(dump(rp), encoding='utf-8', errors='replace'):
            p = line.split()
            if not p: continue
            k = p[0]
            if k == 'TEAMNAME': names[p[2]] = int(p[1]); continue
            if k == 'TYPE': rteam[int(p[1])] = int(p[2]); rtype[int(p[1])] = int(p[3]); continue
            if k == 'TEAM':
                r = int(p[1]); t = int(p[2])
                if r in CUTS: got[('cov', r, t)] = int(p[4]) / 10
                end = r
                continue
            if k == 'T':
                r = int(p[1])
                if r != lastr:
                    if lastr in CUTS:
                        for t in (1, 2):
                            got[('tw', lastr, t)] = cur[(t, 'tw')]; got[('un', lastr, t)] = cur[(t, 'un')]
                    cur = collections.Counter(); lastr = r
                    if r > max(CUTS): break
                i = int(p[2])
                cur[(rteam[i], 'tw' if rtype.get(i, 9) <= 3 else 'un')] += 1
        if team not in names: continue
        me = names[team]
        for c in CUTS:
            # a finished game counts with its final value (last TEAM line) for later cuts
            if ('cov', c, me) in got: cov[c].append(got[('cov', c, me)])
            if ('tw', c, me) in got: tw[c].append((got[('tw', c, me)], got[('tw', c, 3 - me)]))
            if ('un', c, me) in got: un[c].append((got[('un', c, me)], got[('un', c, 3 - me)]))
    def m(v): return statistics.mean(v) if v else float('nan')
    print('%-12s %-22s wins %2d/%-2d | cov %s | towers %s | units r150 %.1f/%.1f' % (
        batch, team, wins, n, ' '.join('%4.1f' % m(cov[c]) for c in CUTS),
        ' '.join('%4.1f/%-4.1f' % (m([a for a, b in tw[c]]), m([b for a, b in tw[c]])) for c in CUTS),
        m([a for a, b in un[150]]), m([b for a, b in un[150]])))
