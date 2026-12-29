#!/usr/bin/env python3
"""death25.py TEAM BATCH... (run from the arena folder): how each side's units (soldier/splasher/mopper) died, r1-300, per game:
'tower' = an enemy tower hit it (DMG from a tower) in its last 3 rounds; 'starve' = paint 0 in its last T line and no
tower hit; 'self' = actor == victim with paint > 0 (disintegrate / other); 'other'."""
import sys, os, glob, collections
sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
from mech25 import dump
team = sys.argv[1]
cnt = collections.Counter(); ng = 0
for b in sys.argv[2:]:
    for rp in sorted(glob.glob(os.path.join('out', b, '*.bc25'))):
        ng += 1
        names = {}; rteam = {}; rtype = {}; lastT = {}; hit = collections.defaultdict(list)
        for line in open(dump(rp)):
            p = line.split()
            if not p: continue
            k = p[0]
            if k == 'TEAMNAME': names[p[2]] = int(p[1])
            elif k == 'TYPE': rteam[int(p[1])] = int(p[2]); rtype[int(p[1])] = int(p[3])
            elif k == 'T':
                lastT[int(p[2])] = (int(p[1]), int(p[5]), int(p[6]))
            elif k == 'E' and len(p) > 4:
                r = int(p[1]); a = int(p[2]); kind = p[3]
                if kind == 'DMG':
                    hit[int(p[4])].append((r, rtype.get(a, 0)))
                elif kind == 'DIE':
                    v = int(p[4]); ty = rtype.get(v, 0)
                    if ty < 4 or r > 300: continue
                    side = 'us' if rteam.get(v) == names.get(team) else 'them'
                    th = any(rr >= r - 3 and t <= 3 for rr, t in hit[v])
                    lt = lastT.get(v, (0, 0, 0))
                    if th: c = 'tower'
                    elif lt[2] == 0: c = 'starve'
                    elif a == v: c = 'self'
                    else: c = 'other'
                    cnt[(side, ty, c)] += 1
nm = {4: 'soldier', 5: 'splasher', 6: 'mopper'}
print('games', ng, '  per game, r1-300')
for side in ('us', 'them'):
    for ty in (4, 5, 6):
        row = ['%s %5.2f' % (c, cnt[(side, ty, c)] / ng) for c in ('tower', 'starve', 'self', 'other')]
        print('%-4s %-8s ' % (side, nm[ty]) + '   '.join(row))
