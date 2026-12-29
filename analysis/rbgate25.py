#!/usr/bin/env python3
"""rbgate25.py TEAM BATCH... (run from the arena folder): per game, our own tower rebuilds (DIED lines: no attributable cause) and the tower-rounds where a
level-1 tower is dry (money < 200, paint < 100 paint), one of our units stands within r^2 2, and the team has 1000-1999
chips (the rebuild needs 2000), split by round window. Pattern intact is not checked."""
import sys, os, glob, collections, statistics
sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
from mech25 import dump
team = sys.argv[1]
W = [(1, 100), (101, 200), (201, 300)]
reb = collections.Counter(); gated = collections.Counter(); ready2k = collections.Counter(); ng = 0
for b in sys.argv[2:]:
    for rp in sorted(glob.glob(os.path.join('out', b, '*.bc25'))):
        ng += 1
        names = {}; rteam = {}; rtype = {}; chips = {}; cur = None; units = []; towers = []
        def flush():
            if cur is None: return
            c = chips.get(cur, 0)
            for (i, x, y, pt) in towers:
                ty = rtype.get(i)
                dry = (ty == 2 and pt < 200) or (ty == 1 and pt < 100)
                if not dry: continue
                if not any((ux - x) ** 2 + (uy - y) ** 2 <= 2 for ux, uy in units): continue
                w = next(k for k, (a, z) in enumerate(W) if a <= cur <= z) if cur <= 300 else None
                if w is None: continue
                if 1000 <= c < 2000: gated[w] += 1
                elif c >= 2000: ready2k[w] += 1
        me = None
        for line in open(dump(rp)):
            p = line.split()
            if not p: continue
            k = p[0]
            if k == 'TEAMNAME': names[p[2]] = int(p[1]); continue
            if k == 'TYPE': rteam[int(p[1])] = int(p[2]); rtype[int(p[1])] = int(p[3]); continue
            if k == 'TEAM':
                if int(p[2]) == names.get(team): chips[int(p[1])] = int(p[3])
                continue
            if k == 'T':
                r = int(p[1])
                if r != cur: flush(); cur = r; units = []; towers = []
                i = int(p[2])
                if rteam.get(i) != names.get(team): continue
                ty = rtype.get(i, 0)
                if ty >= 4: units.append((int(p[3]), int(p[4])))
                elif ty in (1, 2): towers.append((i, int(p[3]), int(p[4]), int(p[6])))
                continue
            if k == 'DIED':
                r = int(p[1]); v = int(p[2])
                if rteam.get(v) == names.get(team) and rtype.get(v, 0) in (1, 2, 3) and r <= 300:
                    w = next(k2 for k2, (a2, z2) in enumerate(W) if a2 <= r <= z2)
                    reb[w] += 1
        flush()
print('games', ng)
for k, (a, z) in enumerate(W):
    print('r%3d-%3d  rebuilds %.2f/game   dry tower + unit adjacent: chips 1000-1999 %.1f tower-rounds/game, chips >=2000 %.1f' % (a, z, reb[k] / ng, gated[k] / ng, ready2k[k] / ng))
